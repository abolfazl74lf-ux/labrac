package com.example.ui.calculators.synthesisexplorer

/**
 * Standardized reagent compatibility tags consumed by Step 8's
 * whole-molecule chemoselectivity matrix to cross-check every
 * suggested transformation against all other functional groups present.
 */
enum class ReagentCompatibilityClass(val shortLabel: String) {
    MILD_HYDRIDE_NABH4("NaBH₄ (Mild Hydride)"),
    LUCHE_NABH4_CECL3("NaBH₄ / CeCl₃ (Luche)"),
    STRONG_HYDRIDE_LAH("LiAlH₄ (Strong Hydride)"),
    PARTIAL_HYDRIDE_DIBAL("DIBAL-H (Partial Hydride)"),
    ORGANOMETALLIC_GRIGNARD("Grignard / RLi"),
    GILMAN_CUPRATE("R₂CuLi (Gilman)"),
    WITTIG_YLIDE("Wittig Ylide"),
    MILD_OXIDANT_DMP_SWERN("DMP / Swern / PCC"),
    STRONG_OXIDANT_JONES_KMNO4("Jones / KMnO₄"),
    ELECTROPHILIC_PERACID_MCPBA("mCPBA (Peracid)"),
    NUCLEOPHILIC_EPOXIDATION_H2O2_OH("H₂O₂ / NaOH"),
    OZONOLYSIS("O₃ (Ozonolysis)"),
    CATALYTIC_HYDROGENATION_PD_C("H₂ / Pd-C"),
    LINDLAR_PARTIAL_H2("H₂ / Lindlar"),
    DISSOLVING_METAL_NA_NH3("Na / NH₃(l)"),
    ELECTROPHILIC_HALOGEN_BR2("Br₂ / Cl₂"),
    RADICAL_NBS("NBS / hν"),
    STRONG_BASE_LDA("LDA (Strong Base)"),
    BULKY_BASE_TBUOK("t-BuOK (Bulky Base)"),
    MILD_BASE_K2CO3("K₂CO₃ (Mild Base)"),
    STRONG_NUCLEOPHILE_SN2("Strong Sₙ2 Nucleophile"),
    STRONG_ACID_H2SO4("Strong Acid (H₃O⁺ / H₂SO₄)"),
    LEWIS_ACID_ALCL3("Lewis Acid (AlCl₃ / BBr₃)"),
    HALOGENATING_SOCL2_PBR3("SOCl₂ / PBr₃"),
    COUPLING_DCC_EDC("EDC / DCC Coupling"),
    PD_CROSS_COUPLING("Pd Cross-Coupling"),
    ACYLATING_AC2O_PY("Ac₂O / AcCl / Base"),
    NEUTRAL_CONDENSATION("Mild / Neutral Condensation")
}

enum class FeasibilityLevel(val label: String) {
    FAVORED("Favored"),
    CONDITIONAL("Conditional"),
    UNFAVORABLE_BLOCKED("Blocked / Unfavorable")
}

/**
 * Pure read-only textbook reaction suggestion anchored to a detected
 * functional group or reactive carbon site.
 */
data class AdvisoryReactionOption(
    val id: String,
    val title: String,
    val productSummary: String,
    val primaryReagent: String,
    val conditions: String,
    val alternativeReagents: List<String> = emptyList(),
    val mechanismTag: String,
    val regioOrStereoNote: String? = null,
    val compatibilityClass: ReagentCompatibilityClass,
    val intrinsicFeasibility: FeasibilityLevel = FeasibilityLevel.FAVORED,
    val intrinsicNote: String? = null,
    val linkedReagentKeywords: List<String> = emptyList()
)
