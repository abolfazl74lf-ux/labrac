package com.example.ui.calculators.synthesisexplorer

/**
 * Exhaustive functional group taxonomy shared across LabRAC's
 * hierarchical functional group detectors (Steps 3–4).
 *
 * Priority integers reflect descending structural complexity so
 * higher-priority motifs (e.g., Carboxylic Acid, Ester, Acetal, Epoxide)
 * claim their core reactive atoms before simpler motifs run.
 */
enum class FunctionalGroupType(
    val defaultDisplayName: String,
    val priority: Int,
    val category: String
) {
    // --- Tier 1–9: Carbonyl & Acid Derivatives ---
    ANHYDRIDE("Anhydride", 100, "Carbonyl"),
    ACYL_HALIDE("Acyl Halide", 95, "Carbonyl"),
    CARBOXYLIC_ACID("Carboxylic Acid", 90, "Carbonyl"),
    CARBAMATE("Carbamate", 86, "Carbonyl"),
    UREA("Urea", 85, "Carbonyl"),
    CARBONATE("Carbonate", 84, "Carbonyl"),
    LACTONE("Lactone", 82, "Carbonyl"),
    PHENYL_ESTER("Phenyl Ester", 81, "Carbonyl"),
    ESTER("Ester", 80, "Carbonyl"),
    IMIDE("Imide", 78, "Carbonyl"),
    LACTAM("Lactam", 77, "Carbonyl"),
    AMIDE("Amide", 76, "Carbonyl"),
    THIOESTER("Thioester", 72, "Carbonyl"),
    ALDEHYDE("Aldehyde", 68, "Carbonyl"),
    KETONE("Ketone", 64, "Carbonyl"),

    // --- Tier 10–12: Multi-Oxygen & Strained Oxygen ---
    ACETAL("Acetal", 58, "Oxygen"),
    KETAL("Ketal", 57, "Oxygen"),
    HEMIACETAL("Hemiacetal", 56, "Oxygen"),
    HEMIKETAL("Hemiketal", 55, "Oxygen"),
    EPOXIDE("Epoxide", 52, "Oxygen"),
    PEROXIDE("Peroxide", 50, "Oxygen"),
    HYDROPEROXIDE("Hydroperoxide", 49, "Oxygen"),

    // --- Tier 13–17: Alcohols, Phenols & Ethers ---
    PHENOL("Phenol", 46, "Oxygen"),
    ENOL("Enol", 44, "Oxygen"),
    PRIMARY_ALCOHOL("1° Alcohol", 40, "Oxygen"),
    SECONDARY_ALCOHOL("2° Alcohol", 39, "Oxygen"),
    TERTIARY_ALCOHOL("3° Alcohol", 38, "Oxygen"),
    SILYL_ETHER("Silyl Ether", 36, "Protecting Group"),
    ARYL_ETHER("Aryl Ether", 32, "Oxygen"),
    CYCLIC_ETHER("Cyclic Ether", 31, "Oxygen"),
    VINYL_ETHER("Vinyl Ether", 30, "Oxygen"),
    DIALKYL_ETHER("Ether", 28, "Oxygen"),

    // --- Nitrogen Groups ---
    PRIMARY_AMIDE("1° Amide", 76, "Nitrogen"),
    SECONDARY_AMIDE("2° Amide", 76, "Nitrogen"),
    TERTIARY_AMIDE("3° Amide", 76, "Nitrogen"),
    SULFONAMIDE("Sulfonamide", 70, "Sulfur"),
    NITRO("Nitro", 60, "Nitrogen"),
    AZIDE("Azide", 59, "Nitrogen"),
    DIAZONIUM("Diazonium", 59, "Nitrogen"),
    NITRILE("Nitrile", 58, "Nitrogen"),
    OXIME("Oxime", 54, "Nitrogen"),
    HYDRAZONE("Hydrazone", 53, "Nitrogen"),
    IMINE("Imine", 52, "Nitrogen"),
    ANILINE("Aniline", 35, "Nitrogen"),
    PRIMARY_AMINE("1° Amine", 34, "Nitrogen"),
    SECONDARY_AMINE("2° Amine", 33, "Nitrogen"),
    TERTIARY_AMINE("3° Amine", 29, "Nitrogen"),
    QUATERNARY_AMMONIUM("Quaternary Ammonium", 28, "Nitrogen"),

    // --- Sulfur & Boron Groups ---
    SULFONIC_ACID("Sulfonic Acid", 69, "Sulfur"),
    SULFONATE_ESTER("Sulfonate Ester", 68, "Sulfur"),
    SULFONE("Sulfone", 51, "Sulfur"),
    SULFOXIDE("Sulfoxide", 48, "Sulfur"),
    DISULFIDE("Disulfide", 42, "Sulfur"),
    THIOL("Thiol", 27, "Sulfur"),
    THIOETHER("Thioether", 26, "Sulfur"),
    BORONIC_ACID("Boronic Acid", 45, "Boron"),
    BORONATE_ESTER("Boronate Ester", 44, "Boron"),

    // --- Halogens ---
    ARYL_HALIDE("Aryl Halide", 24, "Halogen"),
    VINYL_HALIDE("Vinyl Halide", 23, "Halogen"),
    ALKYL_HALIDE("Alkyl Halide", 22, "Halogen"),

    // --- Non-Aromatic π-Systems ---
    TERMINAL_ALKYNE("Terminal Alkyne", 21, "π-System"),
    INTERNAL_ALKYNE("Internal Alkyne", 20, "π-System"),
    ALKYNE("Alkyne", 20, "π-System"),
    ALKENE("Alkene", 18, "π-System")
}

enum class RingSystemType(val displayName: String, val electronicCharacter: String) {
    BENZENE_RING("Benzene Ring", "Neutral Aromatic (6π)"),
    NAPHTHALENE_FUSED("Naphthalene System", "Fused Bicyclic Aromatic (10π)"),
    PYRIDINE_RING("Pyridine Ring", "Electron-Deficient 6-Ring Heterocycle"),
    PYRROLE_RING("Pyrrole Ring", "Electron-Rich 5-Ring Heterocycle"),
    FURAN_RING("Furan Ring", "Electron-Rich 5-Ring Heterocycle"),
    THIOPHENE_RING("Thiophene Ring", "Electron-Rich 5-Ring Heterocycle"),
    INDOLE_RING("Indole System", "Fused Bicyclic Electron-Rich Heterocycle"),
    OTHER_AROMATIC_RING("Aromatic Ring", "Hückel Aromatic Ring")
}

data class DetectedRingSystem(
    val id: String,
    val type: RingSystemType,
    val displayName: String,
    val atomIds: Set<Int>,
    val bondIds: Set<Int>,
    val ringIds: Set<Int>,
    val electronicCharacter: String
)

/**
 * Immutable record of a single perceived functional group with exact claimed atoms
 * and bonds so downstream reactivity engines never double-count motifs.
 */
data class DetectedFunctionalGroup(
    val id: String,
    val type: FunctionalGroupType,
    val displayName: String,
    val coreAtomIds: Set<Int>,
    val anchorAtomId: Int,
    val bondIds: Set<Int>,
    val subClass: String? = null,
    val priority: Int = type.priority
)

/**
 * Unified output of LabRAC's master [FunctionalGroupRegistryEngine].
 */
data class FunctionalGroupReport(
    val groups: List<DetectedFunctionalGroup>,
    val aromaticRings: List<DetectedRingSystem>,
    val valenceWarnings: List<ValenceWarning>,
    val perceivedMolecule: PerceivedMolecule
)

/**
 * Shared hierarchical claim registry passed between functional group detectors
 * (Oxygen/Carbonyl detector → Nitrogen/Sulfur/Halogen/π detectors) to guarantee
 * zero double-counting of carbonyls, oxygens, nitrogens, sulfurs, and halogens.
 */
class ClaimedAtomContext {
    val claimedOxygenIds = mutableSetOf<Int>()
    val claimedCarbonylCarbonIds = mutableSetOf<Int>()
    val claimedNitrogenIds = mutableSetOf<Int>()
    val claimedSulfurIds = mutableSetOf<Int>()
    val claimedBoronIds = mutableSetOf<Int>()
    val claimedHalogenIds = mutableSetOf<Int>()
    val claimedSp3AcetalCarbonIds = mutableSetOf<Int>()
    val claimedBondIds = mutableSetOf<Int>()
    val detectedGroups = mutableListOf<DetectedFunctionalGroup>()

    private var counter = 1
    fun nextId(prefix: String): String = "${prefix}_${counter++}"

    fun record(group: DetectedFunctionalGroup) {
        detectedGroups.add(group)
        claimedBondIds.addAll(group.bondIds)
    }

    fun isCarbonylClaimed(carbonAtomId: Int): Boolean = carbonAtomId in claimedCarbonylCarbonIds
    fun isOxygenClaimed(oxygenAtomId: Int): Boolean = oxygenAtomId in claimedOxygenIds
    fun isNitrogenClaimed(nitrogenAtomId: Int): Boolean = nitrogenAtomId in claimedNitrogenIds
    fun isSulfurClaimed(sulfurAtomId: Int): Boolean = sulfurAtomId in claimedSulfurIds
    fun isBoronClaimed(boronAtomId: Int): Boolean = boronAtomId in claimedBoronIds
    fun isHalogenClaimed(halogenAtomId: Int): Boolean = halogenAtomId in claimedHalogenIds
}
