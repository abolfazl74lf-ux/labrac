package com.example.ui.calculators.synthesisexplorer

/**
 * Pure-Kotlin immutable molecular graph models powering LabRAC's
 * Molecular Graph Reactivity & Site-Specific Synthesis Engine.
 */
enum class SynthesisBondOrder {
    SINGLE,
    DOUBLE,
    TRIPLE,
    AROMATIC,
    WEDGE_UP,
    WEDGE_DOWN;

    fun numericOrder(): Double = when (this) {
        SINGLE, WEDGE_UP, WEDGE_DOWN -> 1.0
        AROMATIC -> 1.5
        DOUBLE -> 2.0
        TRIPLE -> 3.0
    }
}

enum class Hybridization {
    SP,
    SP2,
    SP3
}

data class SynthesisAtom(
    val id: Int,
    val element: String,
    val x: Float,
    val y: Float,
    val formalCharge: Int = 0,
    val showExplicitCarbon: Boolean = false
)

data class SynthesisBond(
    val id: Int,
    val atom1Id: Int,
    val atom2Id: Int,
    val order: SynthesisBondOrder = SynthesisBondOrder.SINGLE,
    val flipDoubleBond: Boolean = false
) {
    fun otherAtom(atomId: Int): Int? = when (atomId) {
        atom1Id -> atom2Id
        atom2Id -> atom1Id
        else -> null
    }

    fun connects(a: Int, b: Int): Boolean =
        (atom1Id == a && atom2Id == b) || (atom1Id == b && atom2Id == a)
}

data class AtomProperties(
    val atomId: Int,
    val degree: Int,
    val bondOrderSum: Double,
    val implicitHydrogens: Int,
    val isInAromaticRing: Boolean,
    val aromaticRingIds: List<Int>,
    val hybridization: Hybridization,
    val neighborAtomIds: List<Int>
)

data class SynthesisMolecule(
    val atoms: List<SynthesisAtom>,
    val bonds: List<SynthesisBond>,
    val title: String = "",
    val atomProperties: Map<Int, AtomProperties> = emptyMap(),
    val aromaticRings: List<List<Int>> = emptyList()
) {
    fun atomById(id: Int): SynthesisAtom? = atoms.firstOrNull { it.id == id }

    fun bondsOf(atomId: Int): List<SynthesisBond> =
        bonds.filter { it.atom1Id == atomId || it.atom2Id == atomId }

    fun bondBetween(a: Int, b: Int): SynthesisBond? =
        bonds.firstOrNull { it.connects(a, b) }

    fun neighborsOf(atomId: Int): List<SynthesisAtom> {
        val map = atoms.associateBy { it.id }
        return bondsOf(atomId).mapNotNull { bond ->
            bond.otherAtom(atomId)?.let { map[it] }
        }
    }

    fun propertiesOf(atomId: Int): AtomProperties? = atomProperties[atomId]
}

enum class SiteType(val label: String, val isChPosition: Boolean = false) {
    // Functional Group Sites
    PHENOL("Phenol (-OH)"),
    PRIMARY_ALCOHOL("1° Alcohol (-OH)"),
    SECONDARY_ALCOHOL("2° Alcohol (-OH)"),
    TERTIARY_ALCOHOL("3° Alcohol (-OH)"),
    ALDEHYDE("Aldehyde (-CHO)"),
    KETONE("Ketone (C=O)"),
    CARBOXYLIC_ACID("Carboxylic Acid (-COOH)"),
    ESTER("Ester (-COOR)"),
    ACID_CHLORIDE("Acid Chloride (-COCl)"),
    AMIDE("Amide (-CONR₂)"),
    ALKENE("Alkene (C=C)"),
    ALKYNE("Alkyne (C≡C)"),
    ALKYL_HALIDE("Alkyl Halide (R–X)"),
    ARYL_HALIDE("Aryl Halide (Ar–X)"),
    PRIMARY_AMINE("1° Amine (-NH₂)"),
    SECONDARY_AMINE("2° Amine (-NHR)"),
    ANILINE("Aniline (Ar–NH₂)"),
    NITRO("Nitro (-NO₂)"),
    NITRILE("Nitrile (-C≡N)"),
    ETHER("Ether (R–O–R)"),
    EPOXIDE("Epoxide (Oxirane)"),
    THIOL("Thiol (-SH)"),

    // Clickable C–H & Ring Position Sites
    AROMATIC_CH("Aromatic C–H", isChPosition = true),
    BENZYLIC_CH("Benzylic C–H", isChPosition = true),
    ALLYLIC_CH("Allylic C–H", isChPosition = true),
    ALPHA_ACIDIC_CH("α-Acidic C–H", isChPosition = true),
    ACTIVE_METHYLENE("Active Methylene (-CH₂-)", isChPosition = true),
    ALIPHATIC_CH("Aliphatic C–H", isChPosition = true)
}

enum class ElectronicClass(val label: String, val isOrthoParaDirector: Boolean) {
    STRONG_ACTIVATOR("Strong Activator (o/p)", true),
    WEAK_ACTIVATOR("Weak Activator (o/p)", true),
    HALOGEN_DEACTIVATOR("Halogen Deactivator (o/p)", true),
    STRONG_DEACTIVATOR("Strong Deactivator (meta)", false)
}

data class SubstituentEffect(
    val substituentAtomId: Int,
    val substituentLabel: String,
    val relationship: String, // "ortho", "meta", "para"
    val electronicClass: ElectronicClass
)

data class EasSiteProfile(
    val overallStatus: String,
    val summary: String,
    val isActivated: Boolean,
    val isStronglyDeactivated: Boolean,
    val friedelCraftsBlocked: Boolean,
    val friedelCraftsBlockReason: String? = null,
    val isFavoredPosition: Boolean,
    val effects: List<SubstituentEffect>
)

data class ReactiveSite(
    val id: String,
    val atomIds: List<Int>,
    val bondIds: List<Int>,
    val primaryAtomId: Int,
    val siteType: SiteType,
    val displayName: String,
    val subtypeDetail: String? = null,
    val isChSite: Boolean = siteType.isChPosition,
    val easProfile: EasSiteProfile? = null
)

enum class SelectivityStatus(val label: String) {
    CHEMOSELECTIVE("Chemoselective"),
    CAUTION_COMPETING_GROUP("Caution — Competing Group"),
    BLOCKED_UNFAVORABLE("Blocked / Unfavorable")
}

enum class SiteReactionCategory {
    TRANSFORM,
    INSTALL
}

/**
 * Declarative graph edit executed cleanly by [GraphMutatorEngine].
 */
sealed class MutationSpec {
    data class AttachSubstituent(val key: String) : MutationSpec()
    data class SwapTerminalAtom(val newElement: String, val oldElements: Set<String>) : MutationSpec()
    data class ChangeBondOrder(val newOrder: SynthesisBondOrder) : MutationSpec()
    data object OxidizePrimaryAlcoholToAcid : MutationSpec()
    data object OxidizeBenzylicToAcid : MutationSpec()
    data object AcylateHeteroatom : MutationSpec()
    data object MethylateHeteroatom : MutationSpec()
    data object TriflateHeteroatom : MutationSpec()
    data object TosylateHeteroatom : MutationSpec()
    data object ReduceCarbonylToAlcohol : MutationSpec()
    data object ReduceEsterOrAcidToAlcohol : MutationSpec()
    data object ReduceAmideToAmine : MutationSpec()
    data object ReduceNitroToAmine : MutationSpec()
    data object ReduceNitrileToAmine : MutationSpec()
    data class AddAcrossMultipleBond(val element1: String, val element2: String) : MutationSpec()
    data object EpoxidizeAlkene : MutationSpec()
    data object DehydrateAlcoholToAlkene : MutationSpec()
    data object ConvertCarbonylToOximeOrImine : MutationSpec()
    data object ReplaceCarbonylWithAlkene : MutationSpec()
    data object HydrolyzeToCarboxylicAcid : MutationSpec()
    data object EsterifyCarboxylicAcid : MutationSpec()
    data object ConvertAcidToChloride : MutationSpec()
    data object ConvertAcidToAmide : MutationSpec()
    data object CrossCoupleAryl : MutationSpec()
    data object GrignardOnCarbonyl : MutationSpec()
    data object NoOp : MutationSpec()
}

data class SiteReactionOption(
    val id: String,
    val title: String,
    val reagentLabel: String,
    val conditions: String,
    val productName: String,
    val category: SiteReactionCategory,
    val selectivityStatus: SelectivityStatus,
    val selectivityNote: String,
    val competingGroups: List<String> = emptyList(),
    val linkedReagentId: String? = null,
    val explanation: String,
    val mutationSpec: MutationSpec = MutationSpec.NoOp
)

data class SiteReactivityResult(
    val selectedSite: ReactiveSite,
    val transformOptions: List<SiteReactionOption>,
    val installOptions: List<SiteReactionOption>
)
