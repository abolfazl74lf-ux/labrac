package com.example.ui.safety.cleaning

enum class ResidueType(val displayName: String) {
    GENERAL_ROUTINE("General Water-Soluble & Routine Lab Residues"),
    ORGANIC_GREASE("Organics, Oils, Fats & Vacuum Grease"),
    STUBBORN_METALS("Stubborn Metals & Inorganic Stains"),
    TRACE_METALS("Trace Metals Analysis (ICP / AA — ppb–ppm)"),
    ULTRA_TRACE_METALS("Ultra-Trace Metals (ICP-MS / Lead in Milk)"),
    ULTRA_TRACE_ORGANICS("Ultra-Trace Organics (LC-MS & Dioxins)"),
    BIOLOGICAL_BSL2("Biological Toxins & BSL-2 Contaminants"),
    CARBONIZED_ORGANIC("Resistant / Carbonized Organic Residues (Last Resort)"),
    CHLORIDE_PREP("Chloride Analysis Prep (Acid-Free Protocol)"),
    PHOSPHATE_SULFUR_P2O5("Phosphate, Sulfur, Vitamin A & Gravimetric P₂O₅"),
    MALODOROUS_SULFUR("Malodorous & Sulfur-Containing Compounds"),
    CALCIUM_SCALE_HYDROXIDES("Calcium Scale, Metal Hydroxides & Alkaline-Insoluble Polymers"),
    PROTEINS_BIOFILMS("Proteins, Bio-Films & Culture Media"),
    INKS_ADHESIVES("Inks, Adhesives & Permanent Marker Labels")
}

enum class LabwareType(val displayName: String) {
    BOROSILICATE_GLASS("Borosilicate Glass (Beakers, Flasks, General)"),
    VOLUMETRIC_GLASS("Volumetric Glassware (Volumetric Flasks & Burettes)"),
    GLASS_PIPETTES("Glass Pipettes (Volumetric & Measuring)"),
    FRITTED_GLASS("Fritted Glassware (Filter Sticks, Sintered Funnels / Gooch)"),
    NMR_EPR_TUBES("NMR & EPR Quartz/Glass Tubes"),
    GLASS_SYRINGE_BARRELS("Glass Syringe Barrels"),
    PTFE_AND_SEALS("PTFE / Teflon Adapters & Rubber-Sealed Glassware"),
    PLASTICWARE("Plasticware (PP, HDPE, LDPE, Polycarbonate)"),
    AUTOMATED_WASHER("Automated Labware Washer (Machine Wash)"),
    DELICATE_METALS_OPTICS("Delicate Metals, Optics & Precision Parts")
}

data class CleaningProtocol(
    val residueType: ResidueType,
    val labwareType: LabwareType,
    val ppeAndSafety: List<String> = emptyList(),
    val criticalWarnings: List<String> = emptyList(),
    val preTreatment: String? = null,
    val steps: List<String> = emptyList(),
    val reagentRecipes: List<String> = emptyList(),
    val dryingAndVerification: List<String> = emptyList(),
    val wasteDisposal: List<String> = emptyList(),
    // Legacy compatibility properties
    val compatibilityWarning: String? = criticalWarnings.takeIf { it.isNotEmpty() }?.joinToString("\n\n"),
    val ppeRequirements: List<String> = ppeAndSafety,
    val rinseAndDry: String = dryingAndVerification.joinToString("\n")
) {
    constructor(
        residueType: ResidueType,
        labwareType: LabwareType,
        compatibilityWarning: String?,
        ppeRequirements: List<String>,
        preTreatment: String?,
        steps: List<String>,
        rinseAndDry: String,
        wasteDisposal: String
    ) : this(
        residueType = residueType,
        labwareType = labwareType,
        ppeAndSafety = ppeRequirements,
        criticalWarnings = compatibilityWarning
            ?.split("\n\n")
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?: emptyList(),
        preTreatment = preTreatment,
        steps = steps,
        reagentRecipes = emptyList(),
        dryingAndVerification = rinseAndDry.takeIf { it.isNotBlank() }?.let(::listOf) ?: emptyList(),
        wasteDisposal = wasteDisposal.takeIf { it.isNotBlank() }?.let(::listOf) ?: emptyList(),
        compatibilityWarning = compatibilityWarning,
        ppeRequirements = ppeRequirements,
        rinseAndDry = rinseAndDry
    )
}
