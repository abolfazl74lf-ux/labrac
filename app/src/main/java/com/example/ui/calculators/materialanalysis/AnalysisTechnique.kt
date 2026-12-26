package com.example.ui.calculators.materialanalysis

/** Type of synthesized material or sample matrix selected by the researcher. */
enum class MaterialType(val label: String) {
    ALL("All Samples"),
    NANOPARTICLES("Nanoparticles"),
    HYDROGEL_POLYMER("Hydrogel / Polymer"),
    POWDER_MOF_CATALYST("Powder / MOF / Catalyst"),
    THIN_FILM("Thin Film / Coating"),
    LIQUID_COLLOID("Liquid / Colloid"),
    ORGANIC_SMALL_MOL("Organic / Small Molecule")
}

/** Analytical goal category for characterization planning. */
enum class AnalysisCategory(val label: String) {
    ALL("All Goals"),
    MORPHOLOGY("Morphology & Size"),
    STRUCTURE("Structure & Bonding"),
    CRYSTAL("Crystal & Phase"),
    THERMAL_ELEMENTAL("Thermal & Elemental"),
    SURFACE_POROSITY("Surface & Porosity"),
    MECHANICAL_HYDROGEL("Mechanical & Hydrogel"),
    ELECTROCHEM_MAGNETIC("Electrochem & Magnetic")
}

/** Whether the measurement preserves the sample for downstream characterization. */
enum class Destructiveness(val label: String) {
    NON_DESTRUCTIVE("Non-destructive"),
    SEMI_DESTRUCTIVE("Semi-destructive"),
    DESTRUCTIVE("Destructive")
}

/** Complete specification of a laboratory characterization technique. */
data class AnalysisTechnique(
    val id: String,
    val name: String,
    val acronym: String,
    val category: AnalysisCategory,
    val compatibleMaterials: List<MaterialType>,
    val measures: String,
    val compatibleStates: List<String>,
    val typicalSampleAmount: String,
    val isDestructive: Boolean,
    val destructiveness: Destructiveness,
    val destructivenessNote: String,
    val samplePrepSteps: List<String>,
    val limitations: String,
    val pairedWith: List<String>,
    /** Recommended testing sequence priority (1 = run earliest / safest, 4 = run last). */
    val testingOrderPriority: Int = if (isDestructive) 4 else 1
)

/** Migrated & expanded scientific rationale shown inside ToolScienceSheet. */
val CHARACTERIZATION_SCIENCE_SECTIONS: List<Pair<String, String>> = listOf(
    "Orthogonal Characterization Principle" to
        "No single analytical instrument can fully prove the identity and quality of a synthesized material. " +
        "Combining independent (orthogonal) methods eliminates artifacts—for example, confirming functional groups by FTIR/NMR, " +
        "phase purity by XRD, morphology by SEM/TEM, and composition by EDS/XPS or ICP-OES.",
    "Recommended Testing Sequence (Non-Destructive First)" to
        "1) Start with rapid, non-destructive bulk & optical checks (UV-Vis/DRS, PL, FTIR, Raman, PXRD, DLS/Zeta, VSM).\n" +
        "2) Move to surface-sensitive & microscopy tools (AFM, XPS, SEM/FESEM, TEM/SAED, BET physisorption).\n" +
        "3) Finish with destructive or irreversible tests (TGA, DSC, tensile/compression, acid-digested ICP-OES/MS, CHNS/O).",
    "Orthogonal Decision Tree" to
        "• Structure & Bonding → FTIR, Raman, ¹H/¹³C NMR, ssNMR, XPS, MS\n" +
        "• Crystal & Phase → PXRD, SC-XRD, SAED, GI-XRD\n" +
        "• Morphology & Size → SEM/FESEM, TEM/HRTEM, AFM, DLS, NTA, SAXS\n" +
        "• Thermal & Elemental → TGA, DSC, EDS/EDX, ICP-OES/MS, CHNS/O, XRF\n" +
        "• Porosity, Rheology & Electrochem → BET/BJH, Rheometry, Swelling, CV, EIS",
    "Practical Hydrogel & Nanomaterial Tip" to
        "For hydrogels, perform wet-state measurements (rheometry, swelling ratio, confocal microscopy) before freeze-drying for SEM, XPS, or BET so native pore collapse does not mislead interpretation. " +
        "For colloidal nanoparticles, run DLS and Zeta potential immediately after synthesis, then dilute in ethanol/water for TEM grid drop-casting."
)
