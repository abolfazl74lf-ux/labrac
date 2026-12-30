package com.example.ui.calculators.synthesisexplorer

import com.example.data.reagents.ChemicalReagent

data class AdvisorySiteBundle(
    val id: String,
    val title: String,
    val subtitle: String?,
    val anchorAtomId: Int,
    val highlightAtomIds: Set<Int>,
    val highlightBondIds: Set<Int>,
    val isFunctionalGroup: Boolean,
    val isChOrRingSite: Boolean,
    val functionalGroup: DetectedFunctionalGroup? = null,
    val easPosition: EasPositionAnalysis? = null,
    val chSite: ChReactivitySite? = null,
    val michaelInfo: MichaelAcceptorInfo? = null,
    val options: List<ChemoselectivityEvaluation>
)

data class FullMolecularAdvisoryReport(
    val formula: String,
    val molarMass: Double,
    val fragmentCount: Int,
    val totalAtomCount: Int,
    val heavyAtomCount: Int,
    val valenceWarnings: List<ValenceWarning>,
    val functionalGroups: List<DetectedFunctionalGroup>,
    val aromaticRings: List<DetectedRingSystem>,
    val michaelAcceptors: List<MichaelAcceptorInfo>,
    val conjugatedDienes: List<ConjugatedDieneInfo>,
    val mostAcidicProton: MostAcidicProtonInfo?,
    val siteBundles: List<AdvisorySiteBundle>,
    val electronicReport: ElectronicAnalysisReport
) {
    fun bundleById(id: String): AdvisorySiteBundle? = siteBundles.firstOrNull { it.id == id }
    fun bundleForAtom(atomId: Int): AdvisorySiteBundle? =
        siteBundles.firstOrNull { it.anchorAtomId == atomId }
            ?: siteBundles.firstOrNull { atomId in it.highlightAtomIds }
}

/**
 * Master Step 8 coordinator executing the complete Steps 2 → 8 read-only
 * Molecular Reactivity & Synthesis Advisor pipeline and linking every option
 * cleanly to the user's curated [ChemicalReagent] database.
 */
object MolecularReactivityAdvisor {

    private val REAGENT_SYNONYMS = mapOf(
        "nabh4" to listOf("sodium borohydride", "nabh4", "nabh₄"),
        "lah" to listOf("lialh4", "lialh₄", "lithium aluminum hydride"),
        "lialh4" to listOf("lialh4", "lialh₄", "lithium aluminum hydride"),
        "dmp" to listOf("dess-martin", "dmp", "periodinane"),
        "mcpba" to listOf("mcpba", "meta-chloroperoxybenzoic"),
        "nbs" to listOf("nbs", "n-bromosuccinimide"),
        "socl2" to listOf("socl2", "socl₂", "thionyl chloride"),
        "pbr3" to listOf("pbr3", "pbr₃", "phosphorus tribromide"),
        "dibal" to listOf("dibal", "dibal-h", "diisobutylaluminum"),
        "tscl" to listOf("tscl", "tosyl chloride", "p-toluenesulfonyl"),
        "mscl" to listOf("mscl", "mesyl chloride", "methanesulfonyl"),
        "pd-c" to listOf("pd/c", "pd-c", "palladium on carbon"),
        "nabh3cn" to listOf("nabh3cn", "nabh₃cn", "cyanoborohydride"),
        "t-buok" to listOf("t-buok", "kotbu", "potassium tert-butoxide"),
        "lda" to listOf("lda", "lithium diisopropylamide"),
        "pcc" to listOf("pcc", "pyridinium chlorochromate"),
        "bbr3" to listOf("bbr3", "bbr₃", "boron tribromide"),
        "grignard" to listOf("grignard", "rmgbr", "organomagnesium")
    )

    fun analyze(
        rawMolecule: SynthesisMolecule,
        allReagents: List<ChemicalReagent> = emptyList()
    ): FullMolecularAdvisoryReport {
        val perceived = rawMolecule.perception ?: MolecularPerceptionEngine.perceive(rawMolecule)
        val fgReport = FunctionalGroupRegistryEngine.analyze(perceived)
        val elecReport = ElectronicSiteEngine.analyze(fgReport)
        val hasHigherAliphatic = elecReport.chSites.any {
            it.type == ChReactivityType.ALIPHATIC_CH && (it.degreeLabel == "2°" || it.degreeLabel == "3°")
        }

        val bundles = mutableListOf<AdvisorySiteBundle>()

        // 1. Functional Group Site Bundles
        for (group in fgReport.groups) {
            val rawOptions = (
                CarbonylOxygenRules.rulesForGroup(group, elecReport) +
                    PiAromaticHalideRules.rulesForGroup(group, elecReport)
                )
            val evaluated = evaluateAndSort(
                rawOptions = rawOptions,
                targetGroupType = group.type,
                targetGroupId = group.id,
                targetAtomId = group.anchorAtomId,
                allGroups = fgReport.groups,
                otherChSites = elecReport.chSites,
                allReagents = allReagents
            )
            bundles += AdvisorySiteBundle(
                id = group.id,
                title = group.displayName,
                subtitle = group.subClass,
                anchorAtomId = group.anchorAtomId,
                highlightAtomIds = group.coreAtomIds,
                highlightBondIds = group.bondIds,
                isFunctionalGroup = true,
                isChOrRingSite = false,
                functionalGroup = group,
                options = evaluated
            )
        }

        // 2. Michael β-Carbon Sites (1,4-Conjugate Addition Hotspots)
        for (michael in elecReport.michaelAcceptors) {
            val rawOptions = PiAromaticHalideRules.rulesForMichaelBeta(michael)
            val evaluated = evaluateAndSort(
                rawOptions = rawOptions,
                targetGroupType = null,
                targetGroupId = null,
                targetAtomId = michael.betaCarbonId,
                allGroups = fgReport.groups,
                otherChSites = elecReport.chSites,
                allReagents = allReagents
            )
            bundles += AdvisorySiteBundle(
                id = "michael_beta_${michael.betaCarbonId}",
                title = "Michael β-Carbon (1,4)",
                subtitle = "Conjugated to ${michael.ewgLabel}",
                anchorAtomId = michael.betaCarbonId,
                highlightAtomIds = setOf(michael.betaCarbonId, michael.alphaCarbonId),
                highlightBondIds = setOf(michael.alkeneBondId),
                isFunctionalGroup = false,
                isChOrRingSite = true,
                michaelInfo = michael,
                options = evaluated
            )
        }

        // 3. Aromatic & Heterocyclic Ring EAS / SₙAr Positions
        for (eas in elecReport.easPositions) {
            val rawOptions = PiAromaticHalideRules.rulesForEasPosition(eas)
            val evaluated = evaluateAndSort(
                rawOptions = rawOptions,
                targetGroupType = null,
                targetGroupId = null,
                targetAtomId = eas.atomId,
                allGroups = fgReport.groups,
                otherChSites = elecReport.chSites,
                allReagents = allReagents
            )
            val label = when {
                eas.isSnArSite -> "Aromatic C–H (${eas.positionLabel} • SₙAr)"
                eas.isStericallyCrowded -> "Aromatic C–H (Crowded)"
                eas.positionLabel.isNotBlank() -> "Aromatic C–H (${eas.positionLabel})"
                else -> "Aromatic C–H (${eas.favoredLevel.label})"
            }
            bundles += AdvisorySiteBundle(
                id = "eas_${eas.atomId}",
                title = label,
                subtitle = eas.directingSummary,
                anchorAtomId = eas.atomId,
                highlightAtomIds = setOf(eas.atomId),
                highlightBondIds = emptySet(),
                isFunctionalGroup = false,
                isChOrRingSite = true,
                easPosition = eas,
                options = evaluated
            )
        }

        // 4. Special & Aliphatic C–H Positions
        for (ch in elecReport.chSites) {
            val rawOptions = PiAromaticHalideRules.rulesForChSite(ch, hasHigherAliphatic)
            val evaluated = evaluateAndSort(
                rawOptions = rawOptions,
                targetGroupType = null,
                targetGroupId = null,
                targetAtomId = ch.atomId,
                allGroups = fgReport.groups,
                otherChSites = elecReport.chSites,
                allReagents = allReagents
            )
            bundles += AdvisorySiteBundle(
                id = "ch_${ch.atomId}",
                title = "${ch.type.label} (${ch.degreeLabel})",
                subtitle = "Est. pKa ${ch.estimatedPkaRange}",
                anchorAtomId = ch.atomId,
                highlightAtomIds = setOf(ch.atomId),
                highlightBondIds = emptySet(),
                isFunctionalGroup = false,
                isChOrRingSite = true,
                chSite = ch,
                options = evaluated
            )
        }

        return FullMolecularAdvisoryReport(
            formula = perceived.molecularFormulaUnicode,
            molarMass = perceived.molarMass,
            fragmentCount = perceived.fragmentCount,
            totalAtomCount = perceived.atoms.size,
            heavyAtomCount = perceived.atoms.count { it.element != "H" },
            valenceWarnings = perceived.valenceWarnings,
            functionalGroups = fgReport.groups,
            aromaticRings = fgReport.aromaticRings,
            michaelAcceptors = elecReport.michaelAcceptors,
            conjugatedDienes = elecReport.conjugatedDienes,
            mostAcidicProton = elecReport.mostAcidicProton,
            siteBundles = bundles,
            electronicReport = elecReport
        )
    }

    private fun evaluateAndSort(
        rawOptions: List<AdvisoryReactionOption>,
        targetGroupType: FunctionalGroupType?,
        targetGroupId: String?,
        targetAtomId: Int?,
        allGroups: List<DetectedFunctionalGroup>,
        otherChSites: List<ChReactivitySite>,
        allReagents: List<ChemicalReagent>
    ): List<ChemoselectivityEvaluation> = rawOptions.map { option ->
        ChemoselectivityMatrixEngine.evaluateOption(
            option = option,
            targetGroupType = targetGroupType,
            targetGroupId = targetGroupId,
            allGroups = allGroups,
            otherChSites = otherChSites,
            targetAtomId = targetAtomId,
            linkedReagentId = resolveLinkedReagentId(option.linkedReagentKeywords, allReagents)
        )
    }.sortedBy { eval ->
        when {
            eval.finalFeasibility == FeasibilityLevel.FAVORED &&
                eval.selectivityStatus == SelectivityStatus.CHEMOSELECTIVE -> 0
            eval.finalFeasibility == FeasibilityLevel.CONDITIONAL ||
                eval.selectivityStatus == SelectivityStatus.CAUTION_COMPETING_GROUP -> 1
            else -> 2
        }
    }

    fun resolveLinkedReagentId(
        keywords: List<String>,
        allReagents: List<ChemicalReagent>
    ): String? {
        if (keywords.isEmpty() || allReagents.isEmpty()) return null
        val expanded = keywords.flatMap { kw ->
            val low = kw.lowercase().trim()
            listOf(low) + (REAGENT_SYNONYMS[low] ?: emptyList())
        }.distinct()

        // 1. Exact ID match
        for (term in expanded) {
            allReagents.firstOrNull { it.id.equals(term, ignoreCase = true) }?.let { return it.id }
        }
        // 2. Formula / Name / CommonName match
        for (term in expanded) {
            if (term.length < 2) continue
            allReagents.firstOrNull { r ->
                r.formula.lowercase().contains(term) ||
                    r.name.lowercase().contains(term) ||
                    (r.commonName?.lowercase()?.contains(term) == true)
            }?.let { return it.id }
        }
        return null
    }
}
