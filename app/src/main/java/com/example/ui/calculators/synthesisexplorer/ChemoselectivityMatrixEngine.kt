package com.example.ui.calculators.synthesisexplorer

enum class CompatibilityVerdict(val label: String) {
    SAFE("Compatible"),
    CAUTION_COMPETING("Competing Group"),
    INCOMPATIBLE_QUENCHED("Incompatible / Quenched")
}

data class GroupConflict(
    val otherGroupId: String,
    val otherGroupType: FunctionalGroupType,
    val otherGroupName: String,
    val verdict: CompatibilityVerdict,
    val reason: String
)

data class ProtectingGroupSuggestion(
    val targetGroupType: FunctionalGroupType,
    val targetGroupName: String,
    val strategyTitle: String,
    val reagentLabel: String,
    val deprotectionNote: String
)

data class ChemoselectivityEvaluation(
    val option: AdvisoryReactionOption,
    val finalFeasibility: FeasibilityLevel,
    val selectivityStatus: SelectivityStatus,
    val conflicts: List<GroupConflict>,
    val protectingSuggestions: List<ProtectingGroupSuggestion>,
    val summaryNote: String,
    val linkedReagentId: String? = null
)

/**
 * Systematic Whole-Molecule Chemoselectivity Matrix & Smart Protecting Group Advisor.
 *
 * Evaluates every `(ReagentCompatibilityClass × FunctionalGroupType)` pair across all
 * spectator groups on the drawn molecule, flags protic quenching, competing electrophiles,
 * acid/base sensitivities, and automatically attaches textbook protecting-group solutions.
 */
object ChemoselectivityMatrixEngine {

    private val ALCOHOL_TYPES = setOf(
        FunctionalGroupType.PRIMARY_ALCOHOL,
        FunctionalGroupType.SECONDARY_ALCOHOL,
        FunctionalGroupType.TERTIARY_ALCOHOL
    )
    private val AMINE_TYPES = setOf(
        FunctionalGroupType.PRIMARY_AMINE,
        FunctionalGroupType.SECONDARY_AMINE,
        FunctionalGroupType.ANILINE
    )
    private val CARBONYL_ELECTROPHILES = setOf(
        FunctionalGroupType.ALDEHYDE,
        FunctionalGroupType.KETONE,
        FunctionalGroupType.ESTER,
        FunctionalGroupType.LACTONE,
        FunctionalGroupType.PHENYL_ESTER,
        FunctionalGroupType.ACYL_HALIDE,
        FunctionalGroupType.ANHYDRIDE
    )

    fun evaluateOption(
        option: AdvisoryReactionOption,
        targetGroupType: FunctionalGroupType?,
        targetGroupId: String?,
        allGroups: List<DetectedFunctionalGroup>,
        otherChSites: List<ChReactivitySite> = emptyList(),
        targetAtomId: Int? = null,
        linkedReagentId: String? = null
    ): ChemoselectivityEvaluation {
        val otherGroups = allGroups.filter { it.id != targetGroupId }
        val conflicts = mutableListOf<GroupConflict>()

        for (other in otherGroups) {
            val pairResult = evaluatePair(option.compatibilityClass, other.type)
            if (pairResult != null) {
                conflicts += GroupConflict(
                    otherGroupId = other.id,
                    otherGroupType = other.type,
                    otherGroupName = other.displayName,
                    verdict = pairResult.first,
                    reason = pairResult.second
                )
            }
        }

        // Cross-check reactive C–H spectators for radical bromination & strong oxidants
        if (option.compatibilityClass == ReagentCompatibilityClass.RADICAL_NBS) {
            val otherBenzylic = otherChSites.any { it.atomId != targetAtomId && it.type == ChReactivityType.BENZYLIC_CH }
            val otherAllylic = otherChSites.any { it.atomId != targetAtomId && it.type == ChReactivityType.ALLYLIC_CH }
            if (otherBenzylic) {
                conflicts += GroupConflict(
                    otherGroupId = "ch_benzylic_competing",
                    otherGroupType = FunctionalGroupType.ALKYL_HALIDE,
                    otherGroupName = "Benzylic C–H",
                    verdict = CompatibilityVerdict.CAUTION_COMPETING,
                    reason = "Competing benzylic C–H site can undergo radical bromination with NBS."
                )
            }
            if (otherAllylic) {
                conflicts += GroupConflict(
                    otherGroupId = "ch_allylic_competing",
                    otherGroupType = FunctionalGroupType.ALKENE,
                    otherGroupName = "Allylic C–H",
                    verdict = CompatibilityVerdict.CAUTION_COMPETING,
                    reason = "Competing allylic C–H site can undergo Wohl–Ziegler bromination with NBS."
                )
            }
        }
        if (option.compatibilityClass == ReagentCompatibilityClass.STRONG_OXIDANT_JONES_KMNO4) {
            val hasBenzylicCh = otherChSites.any { it.atomId != targetAtomId && it.type == ChReactivityType.BENZYLIC_CH }
            if (hasBenzylicCh) {
                conflicts += GroupConflict(
                    otherGroupId = "ch_benzylic_ox",
                    otherGroupType = FunctionalGroupType.ALKENE,
                    otherGroupName = "Benzylic C–H",
                    verdict = CompatibilityVerdict.CAUTION_COMPETING,
                    reason = "Strong oxidants (KMnO₄, hot chromic acid) can oxidize benzylic C–H bonds to –COOH."
                )
            }
        }

        val suggestions = buildProtectingSuggestions(option, targetGroupType, conflicts)

        val hasIncompatible = conflicts.any { it.verdict == CompatibilityVerdict.INCOMPATIBLE_QUENCHED }
        val hasCaution = conflicts.any { it.verdict == CompatibilityVerdict.CAUTION_COMPETING }

        val finalFeasibility = when {
            option.intrinsicFeasibility == FeasibilityLevel.UNFAVORABLE_BLOCKED -> FeasibilityLevel.UNFAVORABLE_BLOCKED
            hasIncompatible || hasCaution -> FeasibilityLevel.CONDITIONAL
            else -> option.intrinsicFeasibility
        }

        val status = when {
            finalFeasibility == FeasibilityLevel.UNFAVORABLE_BLOCKED -> SelectivityStatus.BLOCKED_UNFAVORABLE
            hasIncompatible || hasCaution || finalFeasibility == FeasibilityLevel.CONDITIONAL -> SelectivityStatus.CAUTION_COMPETING_GROUP
            else -> SelectivityStatus.CHEMOSELECTIVE
        }

        val summaryNote = when {
            option.intrinsicFeasibility == FeasibilityLevel.UNFAVORABLE_BLOCKED ->
                option.intrinsicNote ?: option.regioOrStereoNote ?: "Unfavorable or blocked at this site."
            conflicts.isNotEmpty() -> {
                val names = conflicts.map { it.otherGroupName }.distinct().joinToString(", ")
                val prefix = if (hasIncompatible) "Incompatible / quenched by $names." else "Caution — also affects $names."
                val tip = suggestions.firstOrNull()?.let { " Tip: ${it.strategyTitle}." }.orEmpty()
                prefix + tip
            }
            option.intrinsicNote != null -> option.intrinsicNote
            else -> "Chemoselective — compatible with all other detected functional groups."
        }

        return ChemoselectivityEvaluation(
            option = option,
            finalFeasibility = finalFeasibility,
            selectivityStatus = status,
            conflicts = conflicts,
            protectingSuggestions = suggestions,
            summaryNote = summaryNote,
            linkedReagentId = linkedReagentId
        )
    }

    /**
     * Pure matrix lookup returning `null` if SAFE, or `(verdict, reason)` if incompatible/competing.
     */
    fun evaluatePair(
        reagent: ReagentCompatibilityClass,
        other: FunctionalGroupType
    ): Pair<CompatibilityVerdict, String>? = when (reagent) {
        ReagentCompatibilityClass.ORGANOMETALLIC_GRIGNARD -> when (other) {
            FunctionalGroupType.CARBOXYLIC_ACID,
            FunctionalGroupType.SULFONIC_ACID ->
                CompatibilityVerdict.INCOMPATIBLE_QUENCHED to "Protic acid immediately quenches Grignard/RLi via acid–base reaction."
            FunctionalGroupType.PHENOL,
            FunctionalGroupType.PRIMARY_ALCOHOL,
            FunctionalGroupType.SECONDARY_ALCOHOL,
            FunctionalGroupType.TERTIARY_ALCOHOL,
            FunctionalGroupType.THIOL,
            FunctionalGroupType.OXIME ->
                CompatibilityVerdict.INCOMPATIBLE_QUENCHED to "Protic –OH/–SH immediately quenches Grignard/RLi reagents."
            FunctionalGroupType.PRIMARY_AMINE,
            FunctionalGroupType.SECONDARY_AMINE,
            FunctionalGroupType.ANILINE,
            FunctionalGroupType.PRIMARY_AMIDE,
            FunctionalGroupType.SECONDARY_AMIDE,
            FunctionalGroupType.TERMINAL_ALKYNE ->
                CompatibilityVerdict.INCOMPATIBLE_QUENCHED to "Acidic –NH / terminal ≡C–H proton quenches Grignard/RLi reagents."
            FunctionalGroupType.ALDEHYDE,
            FunctionalGroupType.KETONE,
            FunctionalGroupType.ESTER,
            FunctionalGroupType.LACTONE,
            FunctionalGroupType.PHENYL_ESTER,
            FunctionalGroupType.ACYL_HALIDE,
            FunctionalGroupType.ANHYDRIDE,
            FunctionalGroupType.NITRILE,
            FunctionalGroupType.EPOXIDE,
            FunctionalGroupType.NITRO ->
                CompatibilityVerdict.CAUTION_COMPETING to "Competing electrophile reacts rapidly with Grignard/RLi."
            FunctionalGroupType.ALKYL_HALIDE ->
                CompatibilityVerdict.CAUTION_COMPETING to "Risk of metal–halogen exchange or elimination on alkyl halide."
            else -> null
        }

        ReagentCompatibilityClass.STRONG_HYDRIDE_LAH -> when (other) {
            FunctionalGroupType.ALDEHYDE,
            FunctionalGroupType.KETONE,
            FunctionalGroupType.ESTER,
            FunctionalGroupType.LACTONE,
            FunctionalGroupType.PHENYL_ESTER,
            FunctionalGroupType.CARBOXYLIC_ACID,
            FunctionalGroupType.PRIMARY_AMIDE,
            FunctionalGroupType.SECONDARY_AMIDE,
            FunctionalGroupType.TERTIARY_AMIDE,
            FunctionalGroupType.LACTAM,
            FunctionalGroupType.IMIDE,
            FunctionalGroupType.ACYL_HALIDE,
            FunctionalGroupType.ANHYDRIDE,
            FunctionalGroupType.NITRILE,
            FunctionalGroupType.EPOXIDE,
            FunctionalGroupType.NITRO,
            FunctionalGroupType.IMINE,
            FunctionalGroupType.OXIME,
            FunctionalGroupType.HYDRAZONE,
            FunctionalGroupType.AZIDE ->
                CompatibilityVerdict.CAUTION_COMPETING to "LiAlH₄ is unselective and also reduces ${other.defaultDisplayName}."
            FunctionalGroupType.ALKYL_HALIDE ->
                CompatibilityVerdict.CAUTION_COMPETING to "Strong hydride LiAlH₄ can reduce 1°/2° alkyl bromides/iodides to alkanes."
            else -> null
        }

        ReagentCompatibilityClass.PARTIAL_HYDRIDE_DIBAL -> when (other) {
            FunctionalGroupType.ALDEHYDE,
            FunctionalGroupType.KETONE,
            FunctionalGroupType.ESTER,
            FunctionalGroupType.LACTONE,
            FunctionalGroupType.ACYL_HALIDE,
            FunctionalGroupType.NITRILE,
            FunctionalGroupType.EPOXIDE ->
                CompatibilityVerdict.CAUTION_COMPETING to "DIBAL-H can also reduce ${other.defaultDisplayName}."
            FunctionalGroupType.CARBOXYLIC_ACID,
            FunctionalGroupType.PRIMARY_ALCOHOL,
            FunctionalGroupType.SECONDARY_ALCOHOL,
            FunctionalGroupType.PHENOL ->
                CompatibilityVerdict.CAUTION_COMPETING to "Protic –OH consumes an equivalent of DIBAL-H; add excess or protect."
            else -> null
        }

        ReagentCompatibilityClass.MILD_HYDRIDE_NABH4,
        ReagentCompatibilityClass.LUCHE_NABH4_CECL3 -> when (other) {
            FunctionalGroupType.ALDEHYDE,
            FunctionalGroupType.KETONE,
            FunctionalGroupType.ACYL_HALIDE,
            FunctionalGroupType.IMINE,
            FunctionalGroupType.OXIME ->
                CompatibilityVerdict.CAUTION_COMPETING to "NaBH₄ also reduces ${other.defaultDisplayName}."
            // Intentionally SAFE with Esters, Acids, Amides, Nitriles, Nitro, Alkenes, Alkyl Halides, Epoxides, Ethers, Acetals, Phenols, Alcohols!
            else -> null
        }

        ReagentCompatibilityClass.STRONG_OXIDANT_JONES_KMNO4 -> when (other) {
            FunctionalGroupType.PRIMARY_ALCOHOL,
            FunctionalGroupType.SECONDARY_ALCOHOL,
            FunctionalGroupType.ALDEHYDE,
            FunctionalGroupType.ALKENE,
            FunctionalGroupType.TERMINAL_ALKYNE,
            FunctionalGroupType.INTERNAL_ALKYNE,
            FunctionalGroupType.PHENOL,
            FunctionalGroupType.ANILINE,
            FunctionalGroupType.THIOL,
            FunctionalGroupType.THIOETHER,
            FunctionalGroupType.SULFOXIDE ->
                CompatibilityVerdict.CAUTION_COMPETING to "Strong oxidant also oxidizes/cleaves ${other.defaultDisplayName}."
            else -> null
        }

        ReagentCompatibilityClass.MILD_OXIDANT_DMP_SWERN -> when (other) {
            FunctionalGroupType.PRIMARY_ALCOHOL,
            FunctionalGroupType.SECONDARY_ALCOHOL,
            FunctionalGroupType.THIOL ->
                CompatibilityVerdict.CAUTION_COMPETING to "DMP/Swern can also oxidize ${other.defaultDisplayName}."
            // SAFE with Alkenes, Alkynes, Esters, Ketones, Acetals, Epoxides, Alkyl Halides, Silyl Ethers, Nitriles!
            else -> null
        }

        ReagentCompatibilityClass.ELECTROPHILIC_PERACID_MCPBA -> when (other) {
            FunctionalGroupType.ALKENE ->
                CompatibilityVerdict.CAUTION_COMPETING to "mCPBA also epoxidizes competing electron-rich C=C double bonds."
            FunctionalGroupType.THIOETHER ->
                CompatibilityVerdict.CAUTION_COMPETING to "Sulfides oxidize very rapidly to sulfoxides/sulfones with mCPBA."
            FunctionalGroupType.TERTIARY_AMINE,
            FunctionalGroupType.ANILINE ->
                CompatibilityVerdict.CAUTION_COMPETING to "mCPBA oxidizes tertiary/aryl amines to N-oxides."
            FunctionalGroupType.KETONE,
            FunctionalGroupType.ALDEHYDE ->
                CompatibilityVerdict.CAUTION_COMPETING to "Possible Baeyer–Villiger oxidation with excess mCPBA."
            else -> null
        }

        ReagentCompatibilityClass.CATALYTIC_HYDROGENATION_PD_C -> when (other) {
            FunctionalGroupType.ALKENE,
            FunctionalGroupType.TERMINAL_ALKYNE,
            FunctionalGroupType.INTERNAL_ALKYNE,
            FunctionalGroupType.NITRO,
            FunctionalGroupType.NITRILE,
            FunctionalGroupType.AZIDE,
            FunctionalGroupType.IMINE,
            FunctionalGroupType.OXIME ->
                CompatibilityVerdict.CAUTION_COMPETING to "H₂ / Pd-C also reduces ${other.defaultDisplayName}."
            FunctionalGroupType.ARYL_HALIDE ->
                CompatibilityVerdict.CAUTION_COMPETING to "Pd/C can cause competing hydrodehalogenation (Ar–Br/I → Ar–H)."
            else -> null
        }

        ReagentCompatibilityClass.LINDLAR_PARTIAL_H2 -> when (other) {
            FunctionalGroupType.AZIDE,
            FunctionalGroupType.NITRO ->
                CompatibilityVerdict.CAUTION_COMPETING to "H₂ / Lindlar may partially reduce ${other.defaultDisplayName}."
            FunctionalGroupType.INTERNAL_ALKYNE,
            FunctionalGroupType.TERMINAL_ALKYNE ->
                CompatibilityVerdict.CAUTION_COMPETING to "Competing alkyne will also undergo partial cis-hydrogenation."
            else -> null
        }

        ReagentCompatibilityClass.DISSOLVING_METAL_NA_NH3 -> when (other) {
            FunctionalGroupType.ALDEHYDE,
            FunctionalGroupType.KETONE,
            FunctionalGroupType.ESTER,
            FunctionalGroupType.NITRO,
            FunctionalGroupType.ARYL_HALIDE,
            FunctionalGroupType.ALKYL_HALIDE,
            FunctionalGroupType.TERMINAL_ALKYNE ->
                CompatibilityVerdict.CAUTION_COMPETING to "Na / NH₃(l) also reduces or deprotonates ${other.defaultDisplayName}."
            else -> null
        }

        ReagentCompatibilityClass.ELECTROPHILIC_HALOGEN_BR2 -> when (other) {
            FunctionalGroupType.ALKENE,
            FunctionalGroupType.TERMINAL_ALKYNE,
            FunctionalGroupType.INTERNAL_ALKYNE,
            FunctionalGroupType.PHENOL,
            FunctionalGroupType.ANILINE,
            FunctionalGroupType.ENOL ->
                CompatibilityVerdict.CAUTION_COMPETING to "Br₂ reacts rapidly with ${other.defaultDisplayName} (addition or fast ring bromination)."
            else -> null
        }

        ReagentCompatibilityClass.RADICAL_NBS -> when (other) {
            FunctionalGroupType.PHENOL,
            FunctionalGroupType.ANILINE ->
                CompatibilityVerdict.CAUTION_COMPETING to "Electron-rich ${other.defaultDisplayName} undergoes rapid electrophilic ring bromination with NBS."
            FunctionalGroupType.ALKENE ->
                CompatibilityVerdict.CAUTION_COMPETING to "Check for competing allylic bromination or bromohydrin formation."
            else -> null
        }

        ReagentCompatibilityClass.STRONG_BASE_LDA -> when (other) {
            FunctionalGroupType.CARBOXYLIC_ACID,
            FunctionalGroupType.SULFONIC_ACID,
            FunctionalGroupType.PHENOL,
            FunctionalGroupType.PRIMARY_ALCOHOL,
            FunctionalGroupType.SECONDARY_ALCOHOL,
            FunctionalGroupType.TERTIARY_ALCOHOL,
            FunctionalGroupType.THIOL,
            FunctionalGroupType.PRIMARY_AMINE,
            FunctionalGroupType.SECONDARY_AMINE,
            FunctionalGroupType.ANILINE,
            FunctionalGroupType.PRIMARY_AMIDE,
            FunctionalGroupType.SECONDARY_AMIDE ->
                CompatibilityVerdict.INCOMPATIBLE_QUENCHED to "Acidic proton on ${other.defaultDisplayName} quenches strong base (LDA / NaH / n-BuLi)."
            FunctionalGroupType.ALDEHYDE,
            FunctionalGroupType.KETONE,
            FunctionalGroupType.ESTER,
            FunctionalGroupType.ACYL_HALIDE,
            FunctionalGroupType.ALKYL_HALIDE ->
                CompatibilityVerdict.CAUTION_COMPETING to "Risk of competing enolization, aldol, or elimination at ${other.defaultDisplayName}."
            else -> null
        }

        ReagentCompatibilityClass.BULKY_BASE_TBUOK -> when (other) {
            FunctionalGroupType.CARBOXYLIC_ACID,
            FunctionalGroupType.SULFONIC_ACID,
            FunctionalGroupType.PHENOL,
            FunctionalGroupType.THIOL ->
                CompatibilityVerdict.CAUTION_COMPETING to "Acidic group consumes base equivalent (use excess t-BuOK or protect)."
            FunctionalGroupType.ACYL_HALIDE,
            FunctionalGroupType.ANHYDRIDE,
            FunctionalGroupType.ALDEHYDE,
            FunctionalGroupType.KETONE,
            FunctionalGroupType.ALKYL_HALIDE,
            FunctionalGroupType.SULFONATE_ESTER ->
                CompatibilityVerdict.CAUTION_COMPETING to "Competing elimination, aldol, or acyl attack at ${other.defaultDisplayName}."
            else -> null
        }

        ReagentCompatibilityClass.STRONG_NUCLEOPHILE_SN2 -> when (other) {
            FunctionalGroupType.ACYL_HALIDE,
            FunctionalGroupType.ANHYDRIDE,
            FunctionalGroupType.EPOXIDE,
            FunctionalGroupType.ALKYL_HALIDE,
            FunctionalGroupType.SULFONATE_ESTER ->
                CompatibilityVerdict.CAUTION_COMPETING to "Competing electrophile ${other.defaultDisplayName} also reacts with strong Sₙ2 nucleophiles."
            FunctionalGroupType.ALDEHYDE,
            FunctionalGroupType.KETONE ->
                CompatibilityVerdict.CAUTION_COMPETING to "Competing nucleophilic addition or aldol side reaction at ${other.defaultDisplayName}."
            else -> null
        }

        ReagentCompatibilityClass.STRONG_ACID_H2SO4 -> when (other) {
            FunctionalGroupType.ACETAL,
            FunctionalGroupType.KETAL,
            FunctionalGroupType.HEMIACETAL,
            FunctionalGroupType.HEMIKETAL ->
                CompatibilityVerdict.CAUTION_COMPETING to "Acid-labile acetal/ketal hydrolyzes under strongly acidic conditions."
            FunctionalGroupType.SILYL_ETHER ->
                CompatibilityVerdict.CAUTION_COMPETING to "Silyl ether protecting group cleaves under strong acid."
            FunctionalGroupType.EPOXIDE ->
                CompatibilityVerdict.CAUTION_COMPETING to "Strained epoxide undergoes rapid acid-catalyzed ring opening."
            FunctionalGroupType.CARBAMATE ->
                CompatibilityVerdict.CAUTION_COMPETING to "Acid-labile carbamate (e.g., Boc) may deprotect in strong acid."
            FunctionalGroupType.TERTIARY_ALCOHOL ->
                CompatibilityVerdict.CAUTION_COMPETING to "3° alcohol readily dehydrates or ionizes under strong acid."
            FunctionalGroupType.ALKENE ->
                CompatibilityVerdict.CAUTION_COMPETING to "Strong acid can protonate/hydrate/rearrange alkenes."
            FunctionalGroupType.ANILINE,
            FunctionalGroupType.PRIMARY_AMINE,
            FunctionalGroupType.SECONDARY_AMINE,
            FunctionalGroupType.TERTIARY_AMINE ->
                CompatibilityVerdict.CAUTION_COMPETING to "Basic nitrogen protonates in strong acid, altering reactivity."
            else -> null
        }

        ReagentCompatibilityClass.LEWIS_ACID_ALCL3 -> when (other) {
            FunctionalGroupType.ACETAL,
            FunctionalGroupType.KETAL,
            FunctionalGroupType.SILYL_ETHER,
            FunctionalGroupType.EPOXIDE,
            FunctionalGroupType.CARBAMATE ->
                CompatibilityVerdict.CAUTION_COMPETING to "Acid-sensitive ${other.defaultDisplayName} cleaves or opens with AlCl₃ / BBr₃."
            FunctionalGroupType.ANILINE,
            FunctionalGroupType.PRIMARY_AMINE,
            FunctionalGroupType.SECONDARY_AMINE,
            FunctionalGroupType.TERTIARY_AMINE ->
                CompatibilityVerdict.INCOMPATIBLE_QUENCHED to "Basic amine/aniline complexes and deactivates Lewis acid AlCl₃."
            FunctionalGroupType.PHENOL,
            FunctionalGroupType.PRIMARY_ALCOHOL,
            FunctionalGroupType.SECONDARY_ALCOHOL,
            FunctionalGroupType.TERTIARY_ALCOHOL ->
                CompatibilityVerdict.CAUTION_COMPETING to "Free –OH coordinates strongly to Lewis acid and causes side reactions."
            else -> null
        }

        ReagentCompatibilityClass.ACYLATING_AC2O_PY -> when (other) {
            FunctionalGroupType.PRIMARY_ALCOHOL,
            FunctionalGroupType.SECONDARY_ALCOHOL,
            FunctionalGroupType.PHENOL,
            FunctionalGroupType.PRIMARY_AMINE,
            FunctionalGroupType.SECONDARY_AMINE,
            FunctionalGroupType.ANILINE,
            FunctionalGroupType.THIOL ->
                CompatibilityVerdict.CAUTION_COMPETING to "Competing nucleophile ${other.defaultDisplayName} may also be acylated."
            else -> null
        }

        ReagentCompatibilityClass.HALOGENATING_SOCL2_PBR3 -> when (other) {
            FunctionalGroupType.PRIMARY_ALCOHOL,
            FunctionalGroupType.SECONDARY_ALCOHOL,
            FunctionalGroupType.TERTIARY_ALCOHOL,
            FunctionalGroupType.CARBOXYLIC_ACID ->
                CompatibilityVerdict.CAUTION_COMPETING to "SOCl₂ / PBr₃ also converts ${other.defaultDisplayName} into a halide/acyl chloride."
            FunctionalGroupType.ACETAL,
            FunctionalGroupType.KETAL,
            FunctionalGroupType.EPOXIDE,
            FunctionalGroupType.SILYL_ETHER ->
                CompatibilityVerdict.CAUTION_COMPETING to "Acidic by-product HCl/HBr can cleave/open ${other.defaultDisplayName}."
            else -> null
        }

        ReagentCompatibilityClass.OZONOLYSIS -> when (other) {
            FunctionalGroupType.ALKENE,
            FunctionalGroupType.TERMINAL_ALKYNE,
            FunctionalGroupType.INTERNAL_ALKYNE ->
                CompatibilityVerdict.CAUTION_COMPETING to "Ozone also cleaves competing C=C / C≡C π-bonds."
            FunctionalGroupType.THIOETHER,
            FunctionalGroupType.THIOL,
            FunctionalGroupType.ANILINE,
            FunctionalGroupType.PHENOL ->
                CompatibilityVerdict.CAUTION_COMPETING to "Electron-rich heteroatom group is sensitive to ozone oxidation."
            else -> null
        }

        ReagentCompatibilityClass.GILMAN_CUPRATE -> when (other) {
            FunctionalGroupType.CARBOXYLIC_ACID,
            FunctionalGroupType.PHENOL,
            FunctionalGroupType.PRIMARY_ALCOHOL,
            FunctionalGroupType.SECONDARY_ALCOHOL,
            FunctionalGroupType.TERTIARY_ALCOHOL,
            FunctionalGroupType.THIOL ->
                CompatibilityVerdict.INCOMPATIBLE_QUENCHED to "Protic –OH / –SH destroys Gilman cuprate reagents."
            FunctionalGroupType.ACYL_HALIDE,
            FunctionalGroupType.EPOXIDE ->
                CompatibilityVerdict.CAUTION_COMPETING to "Gilman cuprate also reacts with ${other.defaultDisplayName}."
            else -> null
        }

        ReagentCompatibilityClass.WITTIG_YLIDE -> when (other) {
            FunctionalGroupType.ALDEHYDE,
            FunctionalGroupType.KETONE ->
                CompatibilityVerdict.CAUTION_COMPETING to "Competing carbonyl ${other.defaultDisplayName} also undergoes Wittig olefination."
            FunctionalGroupType.CARBOXYLIC_ACID,
            FunctionalGroupType.PHENOL,
            FunctionalGroupType.THIOL ->
                CompatibilityVerdict.INCOMPATIBLE_QUENCHED to "Protic acid quenches the phosphorus ylide."
            else -> null
        }

        ReagentCompatibilityClass.COUPLING_DCC_EDC -> when (other) {
            FunctionalGroupType.PRIMARY_AMINE,
            FunctionalGroupType.SECONDARY_AMINE,
            FunctionalGroupType.ANILINE,
            FunctionalGroupType.PRIMARY_ALCOHOL,
            FunctionalGroupType.SECONDARY_ALCOHOL,
            FunctionalGroupType.CARBOXYLIC_ACID ->
                CompatibilityVerdict.CAUTION_COMPETING to "Competing coupling partner ${other.defaultDisplayName} may cross-react (protect or control stoichiometry)."
            else -> null
        }

        ReagentCompatibilityClass.MILD_BASE_K2CO3 -> when (other) {
            FunctionalGroupType.CARBOXYLIC_ACID,
            FunctionalGroupType.PHENOL,
            FunctionalGroupType.THIOL,
            FunctionalGroupType.SULFONIC_ACID ->
                CompatibilityVerdict.CAUTION_COMPETING to "Mild base also deprotonates acidic ${other.defaultDisplayName}."
            else -> null
        }

        ReagentCompatibilityClass.NUCLEOPHILIC_EPOXIDATION_H2O2_OH -> when (other) {
            FunctionalGroupType.THIOETHER,
            FunctionalGroupType.THIOL,
            FunctionalGroupType.ALDEHYDE ->
                CompatibilityVerdict.CAUTION_COMPETING to "Basic H₂O₂ can also oxidize ${other.defaultDisplayName}."
            else -> null
        }

        ReagentCompatibilityClass.PD_CROSS_COUPLING,
        ReagentCompatibilityClass.NEUTRAL_CONDENSATION -> null
    }

    private fun buildProtectingSuggestions(
        option: AdvisoryReactionOption,
        targetGroupType: FunctionalGroupType?,
        conflicts: List<GroupConflict>
    ): List<ProtectingGroupSuggestion> {
        val out = mutableListOf<ProtectingGroupSuggestion>()
        val seenKeys = mutableSetOf<String>()

        fun addOnce(key: String, suggestion: ProtectingGroupSuggestion) {
            if (seenKeys.add(key)) out.add(suggestion)
        }

        val rClass = option.compatibilityClass

        for (c in conflicts) {
            when {
                // Protic Alcohol clashing with Grignard / Base / Oxidant -> TBS ether
                c.otherGroupType in ALCOHOL_TYPES && rClass in setOf(
                    ReagentCompatibilityClass.ORGANOMETALLIC_GRIGNARD,
                    ReagentCompatibilityClass.GILMAN_CUPRATE,
                    ReagentCompatibilityClass.STRONG_BASE_LDA,
                    ReagentCompatibilityClass.MILD_OXIDANT_DMP_SWERN,
                    ReagentCompatibilityClass.STRONG_OXIDANT_JONES_KMNO4
                ) -> addOnce(
                    "protect_alcohol_tbs",
                    ProtectingGroupSuggestion(
                        targetGroupType = c.otherGroupType,
                        targetGroupName = c.otherGroupName,
                        strategyTitle = "Protect –OH as TBS silyl ether (TBSCl, Imidazole, DMF)",
                        reagentLabel = "TBSCl, Imidazole / DMF",
                        deprotectionNote = "Deprotect cleanly later with TBAF / THF."
                    )
                )

                // Phenol clashing with Grignard / Oxidant / Lewis Acid -> Methyl or TBS ether
                c.otherGroupType == FunctionalGroupType.PHENOL && rClass in setOf(
                    ReagentCompatibilityClass.ORGANOMETALLIC_GRIGNARD,
                    ReagentCompatibilityClass.GILMAN_CUPRATE,
                    ReagentCompatibilityClass.STRONG_OXIDANT_JONES_KMNO4,
                    ReagentCompatibilityClass.LEWIS_ACID_ALCL3,
                    ReagentCompatibilityClass.STRONG_BASE_LDA
                ) -> addOnce(
                    "protect_phenol_tbs",
                    ProtectingGroupSuggestion(
                        targetGroupType = c.otherGroupType,
                        targetGroupName = c.otherGroupName,
                        strategyTitle = "Protect Phenol as Methyl or TBS ether (TBSCl, Imidazole)",
                        reagentLabel = "TBSCl / Imidazole or K₂CO₃ / MeI",
                        deprotectionNote = "Remove TBS with TBAF (or Me with BBr₃)."
                    )
                )

                // Ketone + Ester with LiAlH4 -> Switch to NaBH4!
                targetGroupType == FunctionalGroupType.KETONE &&
                    (c.otherGroupType == FunctionalGroupType.ESTER || c.otherGroupType == FunctionalGroupType.LACTONE) &&
                    rClass == ReagentCompatibilityClass.STRONG_HYDRIDE_LAH -> addOnce(
                    "switch_nabh4",
                    ProtectingGroupSuggestion(
                        targetGroupType = c.otherGroupType,
                        targetGroupName = c.otherGroupName,
                        strategyTitle = "Switch to NaBH₄ (selectively reduces Ketone while leaving Ester intact)",
                        reagentLabel = "NaBH₄ / MeOH, 0 °C",
                        deprotectionNote = "No protecting group needed!"
                    )
                )

                // Aldehyde or Ketone clashing with Grignard / LiAlH4 (when targeting Ester, Halide, Nitrile, etc.) -> Cyclic Acetal
                (c.otherGroupType == FunctionalGroupType.ALDEHYDE || c.otherGroupType == FunctionalGroupType.KETONE) &&
                    rClass in setOf(
                        ReagentCompatibilityClass.ORGANOMETALLIC_GRIGNARD,
                        ReagentCompatibilityClass.STRONG_HYDRIDE_LAH
                    ) -> addOnce(
                    "protect_carbonyl_acetal",
                    ProtectingGroupSuggestion(
                        targetGroupType = c.otherGroupType,
                        targetGroupName = c.otherGroupName,
                        strategyTitle = "Protect carbonyl as Cyclic Acetal (HOCH₂CH₂OH, cat. TsOH, Dean–Stark)",
                        reagentLabel = "Ethylene glycol, cat. TsOH / toluene",
                        deprotectionNote = "Stable to bases, hydrides, and Grignards; deprotect later with aq. H₃O⁺."
                    )
                )

                // Amine / Aniline clashing with Acylation / Oxidant / Friedel-Crafts / Grignard -> Boc or Acetamide
                c.otherGroupType in AMINE_TYPES && rClass in setOf(
                    ReagentCompatibilityClass.ACYLATING_AC2O_PY,
                    ReagentCompatibilityClass.STRONG_OXIDANT_JONES_KMNO4,
                    ReagentCompatibilityClass.LEWIS_ACID_ALCL3,
                    ReagentCompatibilityClass.ORGANOMETALLIC_GRIGNARD,
                    ReagentCompatibilityClass.ELECTROPHILIC_HALOGEN_BR2,
                    ReagentCompatibilityClass.RADICAL_NBS
                ) -> addOnce(
                    "protect_amine_boc",
                    ProtectingGroupSuggestion(
                        targetGroupType = c.otherGroupType,
                        targetGroupName = c.otherGroupName,
                        strategyTitle = if (c.otherGroupType == FunctionalGroupType.ANILINE) {
                            "Protect as Acetamide (Ac₂O, py) or Boc carbamate (Boc₂O, Et₃N)"
                        } else {
                            "Protect as Boc carbamate (Boc₂O, Et₃N)"
                        },
                        reagentLabel = "Boc₂O, Et₃N / DCM (or Ac₂O, py)",
                        deprotectionNote = "Remove Boc with TFA/DCM (or Ac with acid/base hydrolysis)."
                    )
                )

                // Carboxylic Acid clashing with Grignard / Base / Strong Hydride -> Methyl/Benzyl Ester
                c.otherGroupType == FunctionalGroupType.CARBOXYLIC_ACID && rClass in setOf(
                    ReagentCompatibilityClass.ORGANOMETALLIC_GRIGNARD,
                    ReagentCompatibilityClass.STRONG_BASE_LDA,
                    ReagentCompatibilityClass.GILMAN_CUPRATE
                ) -> addOnce(
                    "protect_acid_ester",
                    ProtectingGroupSuggestion(
                        targetGroupType = c.otherGroupType,
                        targetGroupName = c.otherGroupName,
                        strategyTitle = "Protect as Methyl/Benzyl Ester (MeOH, cat. H₂SO₄ or BnBr, K₂CO₃)",
                        reagentLabel = "MeOH / cat. H₂SO₄ or BnBr / K₂CO₃",
                        deprotectionNote = "Deprotect later via LiOH hydrolysis (or H₂/Pd-C for Bn ester)."
                    )
                )

                // Alkene or Nitrile + Nitro with H2/Pd-C -> Chemoselective reduction tip
                targetGroupType == FunctionalGroupType.NITRO &&
                    (c.otherGroupType == FunctionalGroupType.ALKENE || c.otherGroupType == FunctionalGroupType.NITRILE) &&
                    rClass == ReagentCompatibilityClass.CATALYTIC_HYDROGENATION_PD_C -> addOnce(
                    "nitro_selective_${c.otherGroupType.name.lowercase()}",
                    ProtectingGroupSuggestion(
                        targetGroupType = c.otherGroupType,
                        targetGroupName = c.otherGroupName,
                        strategyTitle = "Switch to Fe/HCl or SnCl₂ (reduces –NO₂ cleanly while sparing ${c.otherGroupType.defaultDisplayName})",
                        reagentLabel = "Fe / HCl or SnCl₂·2H₂O",
                        deprotectionNote = "No protecting group needed!"
                    )
                )
            }
        }
        return out
    }
}
