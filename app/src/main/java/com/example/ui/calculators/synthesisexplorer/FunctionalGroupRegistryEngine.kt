package com.example.ui.calculators.synthesisexplorer

/**
 * Master coordinator unifying [MolecularPerceptionEngine] (Step 2),
 * [OxygenCarbonylDetector] (Step 3), and [NitrogenSulfurHalidePiDetector] (Step 4)
 * into a single deterministic, zero-double-counting [FunctionalGroupReport].
 */
object FunctionalGroupRegistryEngine {

    fun analyze(rawMolecule: SynthesisMolecule): FunctionalGroupReport {
        val perceived = rawMolecule.perception ?: MolecularPerceptionEngine.perceive(rawMolecule)
        return analyze(perceived)
    }

    fun analyze(perceived: PerceivedMolecule): FunctionalGroupReport {
        val context = ClaimedAtomContext()
        // Run Oxygen & Carbonyl hierarchy first (claims Anhydrides, Acyl Halides, Acids,
        // Carbamates/Ureas/Carbonates, Esters/Lactones, Imides/Lactams/Amides, Thioesters,
        // Aldehydes, Ketones, Acetals/Hemiacetals, Epoxides, Peroxides, Phenols, Enols,
        // Alcohols, Silyl Ethers, and Ethers).
        OxygenCarbonylDetector.detect(perceived, context)
        // Run Nitrogen, Sulfur, Boron, Halogen, and non-aromatic π-system detectors
        // using the shared claim context.
        NitrogenSulfurHalidePiDetector.detect(perceived, context)

        val sortedGroups = context.detectedGroups.sortedByDescending { it.priority }
        val ringSystems = NitrogenSulfurHalidePiDetector.detectRingSystems(perceived)

        return FunctionalGroupReport(
            groups = sortedGroups,
            aromaticRings = ringSystems,
            valenceWarnings = perceived.valenceWarnings,
            perceivedMolecule = perceived
        )
    }
}
