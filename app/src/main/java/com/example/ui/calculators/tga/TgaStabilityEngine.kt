package com.example.ui.calculators.tga

import java.util.Locale
import kotlin.math.abs

enum class TgaLoiCategory(val label: String) {
    SELF_EXTINGUISHING("Self-Extinguishing ≥ 28%"),
    SLOW_BURNING("Slow-Burning 21–28%"),
    FLAMMABLE("Flammable < 21%")
}

data class TgaLoiResult(
    val loiPct: Double,
    val category: TgaLoiCategory
)

data class TgaCompositionSlice(
    val key: String,
    val label: String,
    val tempWindow: String,
    val weightPct: Double,
    val massMg: Double,
    val colorIndex: Int, // >= 0 uses tgaStepAccentColor; -1 = Ash/Char; -2 = Unassigned/Drift
    val isResidue: Boolean = false,
    val isDrift: Boolean = false
)

data class TgaParentPreset(
    val label: String,
    val formula: String,
    val molarMassGPerMol: Double
)

data class TgaStoichMatch(
    val label: String,
    val molarMassGPerMol: Double,
    val theoreticalLossPct: Double,
    val observedLossPct: Double,
    val errorPct: Double,
    val absErrorPct: Double
)

data class TgaStoichResult(
    val parentMwGPerMol: Double,
    val observedLossPct: Double,
    val deltaMGPerMol: Double,
    val nWaterMolecules: Double,
    val topMatches: List<TgaStoichMatch>
)

data class TgaFillerLoadingResult(
    val isValid: Boolean,
    val effectiveResiduePct: Double,
    val fillerWtPct: Double,
    val matrixWtPct: Double,
    val dryBasisApplied: Boolean,
    val note: String? = null
)

/**
 * Pure Kotlin stability, mass-balance, stoichiometry, filler loading, and export engine
 * for Tab 3 ("Stability & Ash") and the TopAppBar Share action of TGA / DTG Analyzer.
 */
object TgaStabilityEngine {

    private const val WATER_MW = 18.015

    val PARENT_PRESETS: List<TgaParentPreset> = listOf(
        TgaParentPreset("CaC₂O₄·H₂O (146.11)", "CaC₂O₄·H₂O", 146.11),
        TgaParentPreset("CuSO₄·5H₂O (249.68)", "CuSO₄·5H₂O", 249.68),
        TgaParentPreset("CaCO₃ (100.09)", "CaCO₃", 100.09),
        TgaParentPreset("Mg(OH)₂ (58.32)", "Mg(OH)₂", 58.32)
    )

    private val LEAVING_GROUPS: List<Pair<String, Double>> = buildList {
        for (n in 1..10) {
            add("${n} × H₂O" to WATER_MW * n)
        }
        add("CO" to 28.01)
        add("CO₂" to 44.01)
        add("NH₃" to 17.03)
        add("HCl" to 36.46)
        add("SO₂" to 64.06)
        add("NO₂" to 46.01)
        add("MeOH" to 32.04)
        add("EtOH" to 46.07)
        add("Acetone" to 58.08)
        add("DMF" to 73.09)
    }

    /**
     * Van Krevelen empirical Limiting Oxygen Index (LOI) estimate from char residue CR%:
     * LOI = 17.5 + 0.4 * CR%
     * Strictly applies to inert pyrolysis atmospheres (N₂ or Ar).
     */
    fun computeVanKrevelenLoi(charResiduePct: Double, atmosphere: TgaAtmosphere): TgaLoiResult? {
        if (atmosphere != TgaAtmosphere.N2 && atmosphere != TgaAtmosphere.AR) return null
        if (!charResiduePct.isFinite()) return null
        val cr = charResiduePct.coerceIn(0.0, 100.0)
        val loi = 17.5 + 0.4 * cr
        val cat = when {
            loi >= 28.0 -> TgaLoiCategory.SELF_EXTINGUISHING
            loi >= 21.0 -> TgaLoiCategory.SLOW_BURNING
            else -> TgaLoiCategory.FLAMMABLE
        }
        return TgaLoiResult(loiPct = loi, category = cat)
    }

    /**
     * Builds transparent stacked horizontal mass-balance slices matching Tab 2's steps + Ash/Char.
     * Adds an "Unassigned / Drift" slice whenever sum(steps) + residue != 100% by >= 0.4%.
     */
    fun buildCompositionSlices(
        steps: List<TgaDegradationStep>,
        residualPct: Double,
        initialMassMg: Double,
        tFinalC: Double,
        residueLabel: String
    ): List<TgaCompositionSlice> {
        val m0 = initialMassMg.coerceAtLeast(0.0)
        val safeResidue = residualPct.coerceIn(0.0, 100.0)
        val slices = mutableListOf<TgaCompositionSlice>()
        var sumSteps = 0.0

        steps.forEachIndexed { idx, step ->
            val pct = step.weightLossPct.coerceAtLeast(0.0)
            sumSteps += pct
            val name = step.componentAssignment.trim().ifBlank {
                step.label.ifBlank { "Step ${idx + 1}" }
            }
            val window = "${TgaDtgEngine.formatCompact(step.tStartC, 0)}–${TgaDtgEngine.formatCompact(step.tEndC, 0)} °C"
            slices.add(
                TgaCompositionSlice(
                    key = step.id,
                    label = name,
                    tempWindow = window,
                    weightPct = pct,
                    massMg = (pct / 100.0) * m0,
                    colorIndex = idx
                )
            )
        }

        val unassigned = 100.0 - (sumSteps + safeResidue)
        if (unassigned >= 0.4) {
            slices.add(
                TgaCompositionSlice(
                    key = "unassigned_drift",
                    label = "Unassigned / Drift",
                    tempWindow = "Between steps",
                    weightPct = unassigned,
                    massMg = (unassigned / 100.0) * m0,
                    colorIndex = -2,
                    isDrift = true
                )
            )
        }

        val finalResLabel = residueLabel.trim().ifBlank { "Ash / Char Residue" }
        slices.add(
            TgaCompositionSlice(
                key = "final_residue",
                label = finalResLabel,
                tempWindow = "At ${TgaDtgEngine.formatCompact(tFinalC, 0)} °C",
                weightPct = safeResidue,
                massMg = (safeResidue / 100.0) * m0,
                colorIndex = -1,
                isResidue = true
            )
        )

        return slices
    }

    /**
     * Helper A: Stoichiometric leaving-group / hydration loss matcher.
     */
    fun checkStoichiometry(parentMwGPerMol: Double, observedLossPct: Double): TgaStoichResult? {
        if (!parentMwGPerMol.isFinite() || parentMwGPerMol <= 0.1) return null
        if (!observedLossPct.isFinite() || observedLossPct <= 0.0) return null

        val deltaM = parentMwGPerMol * (observedLossPct / 100.0)
        val nWater = deltaM / WATER_MW

        val matches = LEAVING_GROUPS.map { (name, mw) ->
            val theoPct = (mw / parentMwGPerMol) * 100.0
            val err = observedLossPct - theoPct
            TgaStoichMatch(
                label = name,
                molarMassGPerMol = mw,
                theoreticalLossPct = theoPct,
                observedLossPct = observedLossPct,
                errorPct = err,
                absErrorPct = abs(err)
            )
        }.sortedBy { it.absErrorPct }
            .take(5)

        return TgaStoichResult(
            parentMwGPerMol = parentMwGPerMol,
            observedLossPct = observedLossPct,
            deltaMGPerMol = deltaM,
            nWaterMolecules = nWater,
            topMatches = matches
        )
    }

    /**
     * Helper B: Two-component nanocomposite inorganic filler loading calculator:
     * Filler wt% = (R_comp - R_matrix) / (R_filler - R_matrix) * 100%
     */
    fun computeFillerLoading(
        rCompPct: Double,
        rMatrixPct: Double,
        rFillerPct: Double,
        excludeMoisture: Boolean = false,
        moistureLossPct: Double = 0.0
    ): TgaFillerLoadingResult {
        val dryApplied = excludeMoisture && moistureLossPct in 0.05..60.0
        val effectiveRComp = if (dryApplied) {
            (rCompPct / (100.0 - moistureLossPct)) * 100.0
        } else {
            rCompPct
        }
        val denom = rFillerPct - rMatrixPct
        if (!denom.isFinite() || abs(denom) < 0.1) {
            return TgaFillerLoadingResult(
                isValid = false,
                effectiveResiduePct = effectiveRComp,
                fillerWtPct = 0.0,
                matrixWtPct = 0.0,
                dryBasisApplied = dryApplied,
                note = "Pure filler residue and matrix residue must be different."
            )
        }

        val rawFiller = ((effectiveRComp - rMatrixPct) / denom) * 100.0
        if (!rawFiller.isFinite()) {
            return TgaFillerLoadingResult(
                isValid = false,
                effectiveResiduePct = effectiveRComp,
                fillerWtPct = 0.0,
                matrixWtPct = 0.0,
                dryBasisApplied = dryApplied,
                note = "Invalid numeric inputs."
            )
        }

        val clampedFiller = rawFiller.coerceIn(0.0, 100.0)
        val note = when {
            rawFiller < 0.0 -> "Sample residue is below pure matrix char (${TgaDtgEngine.formatCompact(rMatrixPct, 1)}%); clamped to 0 wt%."
            rawFiller > 100.0 -> "Sample residue exceeds pure filler residue (${TgaDtgEngine.formatCompact(rFillerPct, 1)}%); clamped to 100 wt%."
            else -> null
        }

        return TgaFillerLoadingResult(
            isValid = true,
            effectiveResiduePct = effectiveRComp,
            fillerWtPct = clampedFiller,
            matrixWtPct = (100.0 - clampedFiller).coerceIn(0.0, 100.0),
            dryBasisApplied = dryApplied,
            note = note
        )
    }

    /**
     * Publication-ready full TGA / DTG report + smoothed CSV data for Android Share Sheet.
     */
    fun buildFullReport(state: TgaDtgUiState): String = buildString {
        val res = state.analysisResult
        val residualPct = res.residualPct ?: state.curveSummary.finalResiduePct ?: 0.0
        val residualMg = res.residualMg ?: ((residualPct / 100.0) * state.initialMassMg)
        val totalLossPct = (100.0 - residualPct).coerceIn(0.0, 100.0)
        val primaryStep = res.steps.maxByOrNull { it.maxRatePerC }
        val loi = computeVanKrevelenLoi(residualPct, state.atmosphere)

        appendLine("=== TGA / DTG Analysis Report — LabRAC ===")
        appendLine("Sample: ${state.sampleName}")
        appendLine("Atmosphere: ${state.atmosphere.label} | Heating Rate β: ${TgaDtgEngine.formatCompact(state.heatingRateCPerMin, 1)} °C/min | Initial Mass m₀: ${TgaDtgEngine.formatCompact(state.initialMassMg, 2)} mg")
        if (state.notes.isNotBlank()) {
            appendLine("Notes: ${state.notes}")
        }
        appendLine()

        appendLine("--- Thermal Stability & Residue Summary ---")
        appendLine("T5%: ${res.t5PctC?.let { "${TgaDtgEngine.formatCompact(it, 1)} °C" } ?: "N/A (> residue)"}")
        appendLine("T10%: ${res.t10PctC?.let { "${TgaDtgEngine.formatCompact(it, 1)} °C" } ?: "N/A (> residue)"}")
        appendLine("T50%: ${res.t50PctC?.let { "${TgaDtgEngine.formatCompact(it, 1)} °C" } ?: "N/A (> residue)"}")
        primaryStep?.let {
            appendLine("Main T_onset (ISO 11358): ${TgaDtgEngine.formatCompact(it.tOnsetC, 1)} °C")
            appendLine("Main T_max (Strongest DTG): ${TgaDtgEngine.formatCompact(it.tPeakC, 1)} °C")
        }
        res.ipdtC?.let {
            appendLine("IPDT (Doyle): ${TgaDtgEngine.formatCompact(it, 1)} °C")
        }
        loi?.let {
            appendLine(String.format(Locale.US, "Estimated LOI (Van Krevelen): %.1f%% (%s)", it.loiPct, it.category.label))
        }
        val resTitle = state.residueLabel.trim().ifBlank { "Final Ash / Char" }
        appendLine(String.format(Locale.US, "%s: %.2f%% (%.3f mg) | Total Loss: %.2f%%", resTitle, residualPct, residualMg, totalLossPct))
        appendLine()

        appendLine("--- Annotated Degradation Steps ---")
        appendLine("Step,Component_Assignment,T_start_C,T_onset_C,T_max_C,T_end_C,Loss_pct,Loss_mg,Max_DTG_pct_per_C")
        if (state.steps.isEmpty()) {
            appendLine("(No steps detected or defined)")
        } else {
            state.steps.forEachIndexed { idx, s ->
                val cleanAssign = s.componentAssignment.trim().ifBlank { "Unassigned" }.replace(",", ";")
                appendLine(
                    String.format(
                        Locale.US,
                        "%s,%s,%.1f,%.1f,%.1f,%.1f,%.2f,%.3f,%.4f",
                        s.label.ifBlank { "Step ${idx + 1}" },
                        cleanAssign,
                        s.tStartC,
                        s.tOnsetC,
                        s.tPeakC,
                        s.tEndC,
                        s.weightLossPct,
                        s.massLossMg,
                        s.maxRatePerC
                    )
                )
            }
        }
        appendLine()

        appendLine("--- Smoothed TGA + DTG Curve (CSV) ---")
        appendLine("Temp_C,Weight_pct,DTG_pct_per_C")
        if (res.gridPoints.isNotEmpty()) {
            res.gridPoints.forEach { pt ->
                appendLine(
                    String.format(
                        Locale.US,
                        "%.2f,%.3f,%.5f",
                        pt.temperatureC,
                        pt.smoothedWeightPct,
                        pt.negDwDtPerC
                    )
                )
            }
        } else {
            state.points.sortedBy { it.temperatureC }.forEach { pt ->
                appendLine(String.format(Locale.US, "%.2f,%.3f,", pt.temperatureC, pt.weightPct))
            }
        }
    }
}
