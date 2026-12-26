package com.example.ui.calculators.isotherms

import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

enum class DosePredictorMode(val label: String) {
    REQUIRED_DOSE("Required Dose (m/V)"),
    PREDICT_EQUILIBRIUM("Predict Eq. (Ce & R%)")
}

enum class IsothermBadgeTone {
    EMERALD, TEAL, AMBER, PURPLE, RED
}

data class IsothermMechanismInsight(
    val title: String,
    val badge: String,
    val tone: IsothermBadgeTone,
    val highlightValue: String? = null,
    val points: List<String>
)

data class SeparationFactorResult(
    val kL: Double,
    val c0Min: Double,
    val c0Max: Double,
    val rlAtC0Max: Double, // minimum RL (since RL decreases with C0)
    val rlAtC0Min: Double, // maximum RL
    val isSingleValue: Boolean,
    val badge: String,
    val tone: IsothermBadgeTone,
    val explanation: String
)

data class RequiredDoseResult(
    val targetCe: Double,
    val predictedQe: Double,
    val requiredMassGrams: Double,
    val requiredMassMg: Double,
    val dosageGPerL: Double,
    val isWarning: String? = null
)

data class EquilibriumPredictionResult(
    val eqCe: Double,
    val eqQe: Double,
    val removalPct: Double,
    val converged: Boolean
)

data class StandardAdsorptionThermo(
    val sourceModel: IsothermModelType,
    val sourceParamSymbol: String,
    val kRaw: Double,
    val kRawUnit: String,
    val kLPerMol: Double,
    val kEqDimensionless: Double,
    val deltaGKjMol: Double,
    val tempK: Double,
    val spontaneous: Boolean
)

object IsothermThermoEngine {

    /**
     * Computes Hall's dimensionless separation factor RL = 1 / (1 + KL * C0).
     */
    fun computeSeparationFactor(
        kL: Double,
        c0List: List<Double>,
        overrideC0: Double? = null
    ): SeparationFactorResult? {
        if (!kL.isFinite() || kL <= 0.0) return null
        val positiveC0s = if (overrideC0 != null && overrideC0 > 0.0 && overrideC0.isFinite()) {
            listOf(overrideC0)
        } else {
            c0List.filter { it.isFinite() && it > 0.0 }
        }
        if (positiveC0s.isEmpty()) return null

        val c0Min = positiveC0s.minOrNull()!!
        val c0Max = positiveC0s.maxOrNull()!!
        val rlMin = 1.0 / (1.0 + kL * c0Max)
        val rlMax = 1.0 / (1.0 + kL * c0Min)
        val single = abs(c0Max - c0Min) < 1e-12

        val (badge, tone, explanation) = when {
            rlMax < 1e-4 -> Triple(
                "Irreversible",
                IsothermBadgeTone.PURPLE,
                "RL ≈ 0 indicates very strong, essentially irreversible binding across the concentration range."
            )
            rlMax < 1.0 && rlMin > 0.0 -> Triple(
                "Favorable",
                IsothermBadgeTone.EMERALD,
                "0 < RL < 1 confirms favorable adsorption onto the surface at all tested C₀ values."
            )
            abs(rlMax - 1.0) <= 1e-4 && abs(rlMin - 1.0) <= 1e-4 -> Triple(
                "Linear",
                IsothermBadgeTone.TEAL,
                "RL ≈ 1 corresponds to linear equilibrium partitioning with weak concentration curvature."
            )
            else -> Triple(
                "Unfavorable",
                IsothermBadgeTone.RED,
                "RL > 1 indicates unfavorable adsorption under the entered parameters."
            )
        }

        return SeparationFactorResult(
            kL = kL,
            c0Min = c0Min,
            c0Max = c0Max,
            rlAtC0Max = rlMin,
            rlAtC0Min = rlMax,
            isSingleValue = single,
            badge = badge,
            tone = tone,
            explanation = explanation
        )
    }

    /**
     * Generates a physical-chemistry mechanistic interpretation for any fitted isotherm model.
     */
    fun buildInterpretation(
        result: IsothermFitResult,
        capUnit: IsothermCapacityUnit,
        concUnit: IsothermConcUnit
    ): IsothermMechanismInsight {
        val raw = result.rawParams
        val kUnit = AdsorptionIsothermEngine.concBindingUnit(concUnit)
        return when (result.model) {
            IsothermModelType.LANGMUIR -> {
                val qmax = raw["qmax"] ?: Double.NaN
                val kl = raw["KL"] ?: Double.NaN
                IsothermMechanismInsight(
                    title = "Ideal Monolayer Coverage",
                    badge = "Homogeneous Sites",
                    tone = IsothermBadgeTone.PURPLE,
                    highlightValue = "qmax = ${AdsorptionIsothermEngine.formatParam(qmax)} ${capUnit.label}",
                    points = listOf(
                        "Assumes localized monolayer adsorption on energetically identical active sites with no lateral interactions.",
                        "Affinity constant KL = ${AdsorptionIsothermEngine.formatParam(kl)} $kUnit controls how steeply uptake rises at low Ce.",
                        "Check the Hall separation factor RL card below to confirm favorability across your C₀ range."
                    )
                )
            }
            IsothermModelType.FREUNDLICH -> {
                val invN = raw["invNF"] ?: Double.NaN
                val nF = raw["nF"] ?: Double.NaN
                val (badge, tone, desc) = when {
                    !invN.isFinite() -> Triple("Check Fit", IsothermBadgeTone.AMBER, "Heterogeneity factor could not be evaluated.")
                    invN < 1.0 -> Triple(
                        "Favorable (1/nF < 1)",
                        IsothermBadgeTone.EMERALD,
                        "1/nF = ${AdsorptionIsothermEngine.formatParam(invN)} (< 1, nF = ${AdsorptionIsothermEngine.formatParam(nF)}) indicates favorable heterogeneous adsorption; smaller 1/nF means stronger site affinity."
                    )
                    abs(invN - 1.0) <= 0.02 -> Triple(
                        "Linear Partition (1/nF ≈ 1)",
                        IsothermBadgeTone.TEAL,
                        "1/nF ≈ 1 corresponds to linear Henry-type partitioning across a uniform distribution of sites."
                    )
                    else -> Triple(
                        "Cooperative (1/nF > 1)",
                        IsothermBadgeTone.AMBER,
                        "1/nF = ${AdsorptionIsothermEngine.formatParam(invN)} (> 1) suggests unfavorable or cooperative multilayer adsorption at higher Ce."
                    )
                }
                IsothermMechanismInsight(
                    title = "Surface Heterogeneity Analysis",
                    badge = badge,
                    tone = tone,
                    highlightValue = "1/nF = ${AdsorptionIsothermEngine.formatParam(invN)}",
                    points = listOf(
                        desc,
                        "Empirical power-law model with no finite saturation plateau; avoid extrapolating far above your max measured Ce."
                    )
                )
            }
            IsothermModelType.TEMKIN -> {
                val bt = raw["bT"] ?: Double.NaN
                val at = raw["AT"] ?: Double.NaN
                val btKj = if (bt.isFinite()) bt / 1000.0 else Double.NaN
                IsothermMechanismInsight(
                    title = "Linear Heat-of-Sorption Decay",
                    badge = if (btKj.isFinite() && btKj > 8.0) "Strong Binding" else "Moderate Binding",
                    tone = IsothermBadgeTone.TEAL,
                    highlightValue = "bT = ${AdsorptionIsothermEngine.formatParam(btKj)} kJ/mol",
                    points = listOf(
                        "Assumes adsorption heat decreases linearly with surface coverage due to adsorbate–adsorbent interactions.",
                        "Heat-of-adsorption constant bT = ${AdsorptionIsothermEngine.formatParam(bt)} J/mol (${AdsorptionIsothermEngine.formatParam(btKj)} kJ/mol).",
                        "Equilibrium binding constant AT = ${AdsorptionIsothermEngine.formatParam(at)} $kUnit reflects maximum binding energy."
                    )
                )
            }
            IsothermModelType.DUBININ_RADUSHKEVICH -> {
                val eDr = result.drEnergyKjMol
                val qs = raw["qs"] ?: Double.NaN
                if (eDr == null || !eDr.isFinite() || !result.drExactMolarUnits) {
                    IsothermMechanismInsight(
                        title = "Dubinin–Radushkevich Pore Filling",
                        badge = "Mw Needed for E_DR",
                        tone = IsothermBadgeTone.AMBER,
                        highlightValue = "qs = ${AdsorptionIsothermEngine.formatParam(qs)} ${capUnit.label}",
                        points = listOf(
                            "Enter the adsorbate molar mass Mw (g/mol) on the Data tab so Ce can be converted to mol/L for exact E_DR in kJ/mol.",
                            "Once E_DR is available: < 8 kJ/mol = Physisorption, 8–16 kJ/mol = Ion Exchange, > 16 kJ/mol = Chemisorption."
                        )
                    )
                } else {
                    val (badge, tone, mechDesc) = when {
                        eDr < 8.0 -> Triple(
                            "Physisorption",
                            IsothermBadgeTone.TEAL,
                            "E_DR < 8 kJ/mol indicates physical adsorption driven by van der Waals forces, π–π stacking, or weak electrostatic attraction."
                        )
                        eDr <= 16.0 -> Triple(
                            "Ion Exchange",
                            IsothermBadgeTone.AMBER,
                            "8 ≤ E_DR ≤ 16 kJ/mol falls in the classic ion-exchange energy regime involving electrostatic substitution at active sites."
                        )
                        else -> Triple(
                            "Chemisorption",
                            IsothermBadgeTone.PURPLE,
                            "E_DR > 16 kJ/mol indicates strong chemisorption involving covalent or coordinate bond formation with surface functional groups."
                        )
                    }
                    IsothermMechanismInsight(
                        title = "D–R Mean Free Energy of Adsorption",
                        badge = badge,
                        tone = tone,
                        highlightValue = "E_DR = ${AdsorptionIsothermEngine.formatParam(eDr)} kJ/mol",
                        points = listOf(
                            mechDesc,
                            "Theoretical micropore saturation capacity qs = ${AdsorptionIsothermEngine.formatParam(qs)} ${capUnit.label}."
                        )
                    )
                }
            }
            IsothermModelType.SIPS -> {
                val qmax = raw["qmax"] ?: Double.NaN
                val ns = raw["nS"] ?: Double.NaN
                val uniform = ns.isFinite() && abs(ns - 1.0) <= 0.1
                IsothermMechanismInsight(
                    title = "Langmuir–Freundlich Hybrid Capacity",
                    badge = if (uniform) "Near-Langmuir (nS ≈ 1)" else "Heterogeneous (nS = ${AdsorptionIsothermEngine.formatParam(ns)})",
                    tone = if (uniform) IsothermBadgeTone.EMERALD else IsothermBadgeTone.PURPLE,
                    highlightValue = "qmax = ${AdsorptionIsothermEngine.formatParam(qmax)} ${capUnit.label}",
                    points = listOf(
                        "Approaches Freundlich power-law behavior at low Ce and saturates to a Langmuir-like plateau qmax at high Ce.",
                        if (uniform) {
                            "Exponent nS = ${AdsorptionIsothermEngine.formatParam(ns)} is close to 1.0, confirming nearly uniform active sites."
                        } else {
                            "Deviation of nS = ${AdsorptionIsothermEngine.formatParam(ns)} from 1.0 quantifies surface heterogeneity or cooperative binding."
                        }
                    )
                )
            }
            IsothermModelType.REDLICH_PETERSON -> {
                val g = raw["g"] ?: Double.NaN
                val nearLangmuir = g.isFinite() && g >= 0.9
                IsothermMechanismInsight(
                    title = "3-Parameter Hybrid Equilibrium",
                    badge = if (nearLangmuir) "Langmuir Limit (g ≈ 1)" else "Hybrid (g = ${AdsorptionIsothermEngine.formatParam(g)})",
                    tone = if (nearLangmuir) IsothermBadgeTone.EMERALD else IsothermBadgeTone.PURPLE,
                    highlightValue = "g = ${AdsorptionIsothermEngine.formatParam(g)}",
                    points = listOf(
                        "Smoothly bridges Henry/Langmuir behavior (g → 1) and Freundlich heterogeneity (g → 0).",
                        if (nearLangmuir) {
                            "Exponent g = ${AdsorptionIsothermEngine.formatParam(g)} is close to 1.0, meaning the Langmuir model likely captures the data parsimoniously."
                        } else {
                            "Exponent g = ${AdsorptionIsothermEngine.formatParam(g)} indicates departure from ideal monolayer adsorption across the tested range."
                        }
                    )
                )
            }
            IsothermModelType.TOTH -> {
                val qmax = raw["qmax"] ?: Double.NaN
                val nt = raw["nT"] ?: Double.NaN
                val uniform = nt.isFinite() && abs(nt - 1.0) <= 0.1
                IsothermMechanismInsight(
                    title = "Asymmetric Sub-Monolayer Model",
                    badge = if (uniform) "Near-Langmuir (nT ≈ 1)" else "Heterogeneous (nT = ${AdsorptionIsothermEngine.formatParam(nt)})",
                    tone = if (uniform) IsothermBadgeTone.EMERALD else IsothermBadgeTone.PURPLE,
                    highlightValue = "qmax = ${AdsorptionIsothermEngine.formatParam(qmax)} ${capUnit.label}",
                    points = listOf(
                        "Reduces rigorously to Henry's law at low Ce and reaches finite saturation qmax at high Ce.",
                        if (uniform) {
                            "Exponent nT = ${AdsorptionIsothermEngine.formatParam(nt)} ≈ 1.0 points to highly uniform site energies."
                        } else {
                            "Exponent nT = ${AdsorptionIsothermEngine.formatParam(nt)} quantifies asymmetrical energy heterogeneity across adsorption sites."
                        }
                    )
                )
            }
            IsothermModelType.JOVANOVIC -> {
                val qmax = raw["qmax"] ?: Double.NaN
                val kj = raw["KJ"] ?: Double.NaN
                IsothermMechanismInsight(
                    title = "Monolayer with Mechanical Contacts",
                    badge = "Exponential Saturation",
                    tone = IsothermBadgeTone.EMERALD,
                    highlightValue = "qmax = ${AdsorptionIsothermEngine.formatParam(qmax)} ${capUnit.label}",
                    points = listOf(
                        "Refines Langmuir by accounting for mechanical contact collisions between bulk and adsorbed molecules.",
                        "Saturation capacity qmax = ${AdsorptionIsothermEngine.formatParam(qmax)} ${capUnit.label} with affinity KJ = ${AdsorptionIsothermEngine.formatParam(kj)} $kUnit."
                    )
                )
            }
        }
    }

    /**
     * Converts concentration difference dC (in concUnit) to capacity numerator unit (mg/L or mmol/L).
     */
    private fun deltaCToCapacityBasis(
        deltaC: Double,
        concUnit: IsothermConcUnit,
        capacityUnit: IsothermCapacityUnit,
        molarMassGmol: Double?
    ): Double? {
        val mw = molarMassGmol?.takeIf { it > 0.0 }
        return when (capacityUnit) {
            IsothermCapacityUnit.MG_G -> when (concUnit) {
                IsothermConcUnit.MG_L -> deltaC
                IsothermConcUnit.MMOL_L -> mw?.let { deltaC * it }
                IsothermConcUnit.MOL_L -> mw?.let { deltaC * 1000.0 * it }
            }
            IsothermCapacityUnit.MMOL_G -> when (concUnit) {
                IsothermConcUnit.MMOL_L -> deltaC
                IsothermConcUnit.MOL_L -> deltaC * 1000.0
                IsothermConcUnit.MG_L -> mw?.let { deltaC / it }
            }
        }
    }

    /**
     * Mode A: Computes required adsorbent mass to achieve a target removal percentage from C0 in volumeL.
     */
    fun computeRequiredDose(
        result: IsothermFitResult,
        c0: Double,
        volumeL: Double,
        targetRemovalPct: Double,
        temperatureK: Double,
        concUnit: IsothermConcUnit,
        capUnit: IsothermCapacityUnit,
        molarMassGmol: Double?
    ): RequiredDoseResult? {
        if (!result.succeeded) return null
        if (!c0.isFinite() || c0 <= 0.0) return null
        if (!volumeL.isFinite() || volumeL <= 0.0) return null
        if (!targetRemovalPct.isFinite() || targetRemovalPct <= 0.0 || targetRemovalPct >= 100.0) return null

        val targetCe = c0 * (1.0 - targetRemovalPct / 100.0)
        if (targetCe <= 0.0) return null
        val predQe = AdsorptionIsothermEngine.evalModel(
            model = result.model,
            rawParams = result.rawParams,
            ce = targetCe,
            temperatureK = temperatureK,
            concUnit = concUnit,
            molarMassGmol = molarMassGmol
        )
        if (!predQe.isFinite() || predQe <= 1e-12) return null
        val deltaBasis = deltaCToCapacityBasis(c0 - targetCe, concUnit, capUnit, molarMassGmol) ?: return null
        val massGrams = (deltaBasis * volumeL) / predQe
        if (!massGrams.isFinite() || massGrams <= 0.0) return null

        val warning = if (result.model == IsothermModelType.TEMKIN && predQe < 0.0) {
            "Temkin predicts negative qe at very low Ce."
        } else null

        return RequiredDoseResult(
            targetCe = targetCe,
            predictedQe = predQe,
            requiredMassGrams = massGrams,
            requiredMassMg = massGrams * 1000.0,
            dosageGPerL = massGrams / volumeL,
            isWarning = warning
        )
    }

    /**
     * Mode B: Solves mass balance (C0 - Ce) * V / m = qe_hat(Ce) via fast bisection on (0, C0).
     */
    fun predictEquilibrium(
        result: IsothermFitResult,
        c0: Double,
        volumeL: Double,
        massGrams: Double,
        temperatureK: Double,
        concUnit: IsothermConcUnit,
        capUnit: IsothermCapacityUnit,
        molarMassGmol: Double?
    ): EquilibriumPredictionResult? {
        if (!result.succeeded) return null
        if (!c0.isFinite() || c0 <= 0.0) return null
        if (!volumeL.isFinite() || volumeL <= 0.0) return null
        if (!massGrams.isFinite() || massGrams <= 0.0) return null

        fun residual(ce: Double): Double {
            val deltaBasis = deltaCToCapacityBasis(c0 - ce, concUnit, capUnit, molarMassGmol) ?: return Double.NaN
            val qBalance = (deltaBasis * volumeL) / massGrams
            val qModel = AdsorptionIsothermEngine.evalModel(
                model = result.model,
                rawParams = result.rawParams,
                ce = ce,
                temperatureK = temperatureK,
                concUnit = concUnit,
                molarMassGmol = molarMassGmol
            )
            return qBalance - qModel
        }

        var lo = max(c0 * 1e-12, 1e-15)
        var hi = c0 * (1.0 - 1e-12)
        var fLo = residual(lo)
        var fHi = residual(hi)
        if (!fLo.isFinite() || !fHi.isFinite()) return null

        // Clamp edge cases if equilibrium lies virtually at zero or C0
        if (fLo <= 0.0) {
            val qAtLo = AdsorptionIsothermEngine.evalModel(result.model, result.rawParams, lo, temperatureK, concUnit, molarMassGmol)
                .coerceAtLeast(0.0)
            return EquilibriumPredictionResult(eqCe = lo, eqQe = qAtLo, removalPct = 100.0, converged = true)
        }
        if (fHi >= 0.0) {
            return EquilibriumPredictionResult(eqCe = c0, eqQe = 0.0, removalPct = 0.0, converged = true)
        }

        var mid = 0.5 * (lo + hi)
        var converged = false
        for (iter in 0 until 85) {
            mid = 0.5 * (lo + hi)
            val fMid = residual(mid)
            if (!fMid.isFinite()) break
            if (abs(fMid) <= 1e-9 || abs(hi - lo) <= 1e-11 * max(1.0, c0)) {
                converged = true
                break
            }
            if (fMid > 0.0) {
                lo = mid
            } else {
                hi = mid
            }
        }
        val finalQe = AdsorptionIsothermEngine.evalModel(
            model = result.model,
            rawParams = result.rawParams,
            ce = mid,
            temperatureK = temperatureK,
            concUnit = concUnit,
            molarMassGmol = molarMassGmol
        ).coerceAtLeast(0.0)
        val removalPct = (((c0 - mid) / c0) * 100.0).coerceIn(0.0, 100.0)
        return EquilibriumPredictionResult(
            eqCe = mid,
            eqQe = finalQe,
            removalPct = removalPct,
            converged = converged || abs(hi - lo) <= 1e-6 * max(1.0, c0)
        )
    }

    /**
     * Computes IUPAC/Lima standard dimensionless K°eq = K_(L/mol) * C° (C° = 1 mol/L)
     * and single-temperature ΔG° = -R * T * ln(K°eq) in kJ/mol.
     *
     * Prefers the selected model if it has a compatible affinity constant (Langmuir KL,
     * Sips KS, Toth KT, or Jovanovic KJ); otherwise falls back to Langmuir KL when available.
     */
    fun computeStandardThermo(
        selectedResult: IsothermFitResult?,
        langmuirResult: IsothermFitResult?,
        concUnit: IsothermConcUnit,
        tempK: Double,
        molarMassGmol: Double?
    ): StandardAdsorptionThermo? {
        if (!tempK.isFinite() || tempK <= 0.0) return null
        val candidate = listOfNotNull(selectedResult, langmuirResult).firstOrNull { res ->
            res.succeeded && affinityParamForModel(res) != null
        } ?: return null

        val (symbol, kRaw) = affinityParamForModel(candidate) ?: return null
        if (!kRaw.isFinite() || kRaw <= 0.0) return null

        val kLPerMol = when (concUnit) {
            IsothermConcUnit.MG_L -> {
                val mw = molarMassGmol?.takeIf { it > 0.0 && it.isFinite() } ?: return null
                kRaw * mw * 1000.0
            }
            IsothermConcUnit.MMOL_L -> kRaw * 1000.0
            IsothermConcUnit.MOL_L -> kRaw
        }
        val kEq = kLPerMol * 1.0 // C° = 1 mol/L (dimensionless standard state)
        if (!kEq.isFinite() || kEq <= 0.0) return null
        val deltaGKj = -AdsorptionIsothermEngine.GAS_CONSTANT_KJ_MOL_K * tempK * ln(kEq)
        if (!deltaGKj.isFinite()) return null

        return StandardAdsorptionThermo(
            sourceModel = candidate.model,
            sourceParamSymbol = symbol,
            kRaw = kRaw,
            kRawUnit = AdsorptionIsothermEngine.concBindingUnit(concUnit),
            kLPerMol = kLPerMol,
            kEqDimensionless = kEq,
            deltaGKjMol = deltaGKj,
            tempK = tempK,
            spontaneous = deltaGKj < 0.0
        )
    }

    private fun affinityParamForModel(res: IsothermFitResult): Pair<String, Double>? = when (res.model) {
        IsothermModelType.LANGMUIR -> res.rawParams["KL"]?.let { "KL" to it }
        IsothermModelType.SIPS -> res.rawParams["KS"]?.let { "KS" to it }
        IsothermModelType.TOTH -> res.rawParams["KT"]?.let { "KT" to it }
        IsothermModelType.JOVANOVIC -> res.rawParams["KJ"]?.let { "KJ" to it }
        else -> null
    }

    /**
     * Builds a publication-ready text & CSV share report across all 8 models and selected details.
     */
    fun buildShareReport(
        experiment: IsothermExperiment,
        suite: IsothermFitSuite?,
        selectedModel: IsothermModelType?,
        rlResult: SeparationFactorResult?,
        thermoResult: StandardAdsorptionThermo?
    ): Pair<String, String> {
        val subject = "Adsorption Isotherm Report — ${experiment.title}"
        val sb = StringBuilder()
        sb.appendLine("ADSORPTION ISOTHERM FITTER REPORT")
        sb.appendLine("Experiment: ${experiment.title}")
        if (experiment.notes.isNotBlank()) sb.appendLine("Notes: ${experiment.notes}")
        sb.appendLine("Mode: ${experiment.inputModeEnum().chipLabel}")
        sb.appendLine("Temperature: ${experiment.temperatureDisplay()} (${fmt(suite?.temperatureK ?: experiment.tempUnitEnum().toKelvin(IsothermMath.parseDouble(experiment.tempText) ?: 25.0), 2)} K)")
        if (experiment.inputModeEnum() == IsothermInputMode.BATCH) {
            sb.appendLine("Batch Setup: V = ${experiment.volumeText} ${experiment.volumeUnitEnum().label}, m = ${experiment.massText} ${experiment.massUnitEnum().label}")
        }
        sb.appendLine("Units: Ce (${experiment.concUnitEnum().label}), qe (${experiment.capacityUnitEnum().label})")
        val mw = IsothermMath.parseDouble(experiment.molarMassText)
        sb.appendLine("Adsorbate Mw: ${if (mw != null && mw > 0) "${fmt(mw, 2)} g/mol" else "Not set"}")
        sb.appendLine()

        if (suite == null || suite.results.isEmpty()) {
            sb.appendLine("RAW DATA (${experiment.rows.size} rows)")
            sb.appendLine(if (experiment.inputModeEnum() == IsothermInputMode.BATCH) "C0,Ce,qe,Removal%" else "Ce,qe")
            IsothermMath.computeSortedPoints(experiment).forEach { pt ->
                if (experiment.inputModeEnum() == IsothermInputMode.BATCH) {
                    sb.appendLine("${fmt(pt.c0 ?: 0.0, 4)},${fmt(pt.ce, 4)},${fmt(pt.qe, 4)},${fmt(pt.removalPct ?: 0.0, 2)}")
                } else {
                    sb.appendLine("${fmt(pt.ce, 4)},${fmt(pt.qe, 4)}")
                }
            }
            return subject to sb.toString()
        }

        sb.appendLine("RANKED 8-MODEL COMPARISON (Sorted by AICc, N = ${suite.nPoints})")
        sb.appendLine("Rank,Model,R2,AdjR2,AIC,AICc,DeltaAICc,Weight%,RMSE,ChiSq")
        suite.results.forEachIndexed { idx, res ->
            if (res.succeeded) {
                sb.appendLine(
                    "${idx + 1},${res.model.shortName},${fmt(res.r2, 4)},${fmt(res.adjR2, 4)}," +
                        "${fmt(res.aic, 2)},${fmt(res.aicc, 2)},${fmt(res.deltaAicc, 2)}," +
                        "${fmt(res.akaikeWeightPct, 1)},${AdsorptionIsothermEngine.formatParam(res.rmse)}," +
                        "${AdsorptionIsothermEngine.formatParam(res.chiSq)}"
                )
            } else {
                sb.appendLine("${idx + 1},${res.model.shortName},FAILED,-,-,-,-,-,-,-")
            }
        }
        sb.appendLine()

        val activeRes = suite.results.firstOrNull { it.model == selectedModel && it.succeeded } ?: suite.bestModel
        if (activeRes != null) {
            sb.appendLine("SELECTED MODEL DETAILS: ${activeRes.model.displayName}")
            sb.appendLine("Equation: ${activeRes.model.equationLabel}")
            activeRes.params.forEach { p ->
                sb.appendLine("  ${p.symbol} (${p.label}) = ${p.formattedValue} ${p.unit}")
            }
            activeRes.drEnergyKjMol?.let { e ->
                sb.appendLine("  E_DR = ${AdsorptionIsothermEngine.formatParam(e)} kJ/mol")
            }
            if (rlResult != null) {
                val rlText = if (rlResult.isSingleValue) {
                    AdsorptionIsothermEngine.formatParam(rlResult.rlAtC0Min)
                } else {
                    "${AdsorptionIsothermEngine.formatParam(rlResult.rlAtC0Max)} – ${AdsorptionIsothermEngine.formatParam(rlResult.rlAtC0Min)}"
                }
                sb.appendLine("  Langmuir Separation Factor RL = $rlText (${rlResult.badge})")
            }
            if (thermoResult != null) {
                sb.appendLine("  Dimensionless K°eq (${thermoResult.sourceModel.shortName} ${thermoResult.sourceParamSymbol}) = ${AdsorptionIsothermEngine.formatScientific(thermoResult.kEqDimensionless)}")
                sb.appendLine("  ΔG° (${fmt(thermoResult.tempK, 2)} K) = ${fmt(thermoResult.deltaGKjMol, 2)} kJ/mol")
            }
            sb.appendLine()
            sb.appendLine("RAW + FITTED DATA CSV (${activeRes.model.shortName})")
            sb.appendLine("Ce,qe_exp,qe_fit,residual")
            activeRes.residuals.forEach { pt ->
                sb.appendLine("${fmt(pt.ce, 4)},${fmt(pt.qeObserved, 4)},${fmt(pt.qePredicted, 4)},${fmt(pt.residual, 4)}")
            }
        }

        return subject to sb.toString()
    }

    private fun fmt(v: Double, decimals: Int): String =
        if (!v.isFinite()) "—" else String.format(Locale.US, "%.${decimals}f", v)
}
