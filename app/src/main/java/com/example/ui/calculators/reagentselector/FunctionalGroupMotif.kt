package com.example.ui.calculators.reagentselector

/**
 * Offline skeletal organic functional group motifs rendered natively via Compose Canvas.
 * Covers all core hydrocarbons, oxygen/nitrogen/sulfur groups, halogens, organometallics,
 * aromatics, and reaction intermediates used across the Reagent Selector database.
 */
sealed class FunctionalGroupMotif {
    // Hydrocarbons & pi-Systems
    data object ALKANE : FunctionalGroupMotif()
    data object ALKENE : FunctionalGroupMotif()
    data object TERMINAL_ALKENE : FunctionalGroupMotif()
    data object CIS_ALKENE : FunctionalGroupMotif()
    data object TRANS_ALKENE : FunctionalGroupMotif()
    data object ALKYNE : FunctionalGroupMotif()
    data object TERMINAL_ALKYNE : FunctionalGroupMotif()
    data object CONJUGATED_DIENE : FunctionalGroupMotif()
    data object CYCLOPROPANE : FunctionalGroupMotif()
    data object CYCLOHEXANE : FunctionalGroupMotif()
    data object CYCLOHEXADIENE : FunctionalGroupMotif()

    // Oxygen Functional Groups
    data object PRIMARY_ALCOHOL : FunctionalGroupMotif()
    data object SECONDARY_ALCOHOL : FunctionalGroupMotif()
    data object TERTIARY_ALCOHOL : FunctionalGroupMotif()
    data object ALDEHYDE : FunctionalGroupMotif()
    data object KETONE : FunctionalGroupMotif()
    data object CARBOXYLIC_ACID : FunctionalGroupMotif()
    data object ESTER : FunctionalGroupMotif()
    data object ACID_CHLORIDE : FunctionalGroupMotif()
    data object ANHYDRIDE : FunctionalGroupMotif()
    data object ETHER : FunctionalGroupMotif()
    data object EPOXIDE : FunctionalGroupMotif()
    data object VICINAL_DIOL : FunctionalGroupMotif()
    data object ENONE : FunctionalGroupMotif()
    data object ACETAL : FunctionalGroupMotif()
    data object TOSYLATE_MESYLATE : FunctionalGroupMotif()
    data object SILYL_ETHER : FunctionalGroupMotif()
    data object OZONIDE : FunctionalGroupMotif()
    data object ENOLATE : FunctionalGroupMotif()

    // Nitrogen & Sulfur Groups
    data object PRIMARY_AMINE : FunctionalGroupMotif()
    data object SECONDARY_AMINE : FunctionalGroupMotif()
    data object AMIDE : FunctionalGroupMotif()
    data object NITRILE : FunctionalGroupMotif()
    data object IMINE : FunctionalGroupMotif()
    data object OXIME : FunctionalGroupMotif()
    data object NITRO_ALKANE : FunctionalGroupMotif()
    data object AZIDE : FunctionalGroupMotif()
    data object THIOL : FunctionalGroupMotif()
    data object SULFIDE : FunctionalGroupMotif()
    data object SULFOXIDE : FunctionalGroupMotif()
    data object SULFONE : FunctionalGroupMotif()
    data object THIOACETAL : FunctionalGroupMotif()

    // Halogens, Boron & Organometallics
    data object ALKYL_HALIDE : FunctionalGroupMotif()
    data object GEM_DIHALIDE : FunctionalGroupMotif()
    data object VIC_DIHALIDE : FunctionalGroupMotif()
    data object HALOHYDRIN : FunctionalGroupMotif()
    data object GRIGNARD_RMGX : FunctionalGroupMotif()
    data object ALKYLBORANE : FunctionalGroupMotif()

    // Aromatics
    data object BENZENE : FunctionalGroupMotif()
    data object ALKYLARENE : FunctionalGroupMotif()
    data object NITROARENE : FunctionalGroupMotif()
    data object ARYL_HALIDE : FunctionalGroupMotif()
    data object PHENOL : FunctionalGroupMotif()
    data object ANILINE : FunctionalGroupMotif()
    data object ACYL_ARENE : FunctionalGroupMotif()
    data object BENZOIC_ACID : FunctionalGroupMotif()
    data object BENZYL_HALIDE : FunctionalGroupMotif()
    data object ARYL_SULFONIC_ACID : FunctionalGroupMotif()
    data object DIAZONIUM : FunctionalGroupMotif()

    // Fallback for unusual substrates
    data class GENERIC_SUBSTRATE(val label: String) : FunctionalGroupMotif()
}

/**
 * Specification for rendering a complete offline ChemDraw-style reaction scheme.
 */
data class ReactionSchemeSpec(
    val reactantMotif: FunctionalGroupMotif,
    val productMotif: FunctionalGroupMotif,
    val reagentAboveArrow: String,
    val conditionsBelowArrow: String,
    val isEquilibrium: Boolean = false,
    val stereoBadge: String? = null
)
