package com.example.ui.safety.cleaning

class CleaningProtocolRepository {
    fun getProtocol(residue: ResidueType, labware: LabwareType): CleaningProtocol {
        val profile = materialProfileFor(labware)
        val draft = ProtocolDraft()

        when (residue) {
            ResidueType.GENERAL_ROUTINE,
            ResidueType.ORGANIC_GREASE,
            ResidueType.STUBBORN_METALS,
            ResidueType.TRACE_METALS,
            ResidueType.ULTRA_TRACE_METALS,
            ResidueType.ULTRA_TRACE_ORGANICS,
            ResidueType.BIOLOGICAL_BSL2 -> applyCoreResidueProtocol(residue, labware, profile, draft)

            ResidueType.CARBONIZED_ORGANIC,
            ResidueType.CHLORIDE_PREP,
            ResidueType.PHOSPHATE_SULFUR_P2O5,
            ResidueType.MALODOROUS_SULFUR,
            ResidueType.CALCIUM_SCALE_HYDROXIDES,
            ResidueType.PROTEINS_BIOFILMS,
            ResidueType.INKS_ADHESIVES -> applySpecializedResidueProtocol(residue, labware, profile, draft)
        }

        val combinedPreTreatment = listOfNotNull(
            profile.preHandlingNote,
            draft.preTreatment
        ).takeIf { it.isNotEmpty() }?.joinToString("\n\n")

        val mergedRecipes = (draft.recipes + profile.materialRecipes).distinct()
        val mergedSteps = draft.steps.distinct()
        val mergedWarnings = (draft.warnings + profile.materialWarnings).toMutableList()
        val mergedWaste = draft.wasteDisposal.toMutableList()

        val mergedDrying = (draft.dryingSteps + profile.defaultDryingAndCheck)
            .distinct()
            .let { lines ->
                if (residue == ResidueType.ULTRA_TRACE_ORGANICS ||
                    residue == ResidueType.TRACE_METALS ||
                    residue == ResidueType.ULTRA_TRACE_METALS
                ) {
                    lines.filterNot {
                        it.startsWith("Oven dry", ignoreCase = true) ||
                            it.startsWith("Dry borosilicate", ignoreCase = true)
                    }
                } else {
                    lines
                }
            }
            .toMutableList()

        // Universal Check 1: Volatile organic solvent oven-safety check
        val activeProtocolText = buildString {
            combinedPreTreatment?.let { append(it).append(' ') }
            mergedSteps.forEach { append(it).append(' ') }
            mergedRecipes.forEach { append(it).append(' ') }
            mergedDrying.forEach { append(it).append(' ') }
        }.lowercase()

        val usesVolatileSolvent = listOf(
            "acetone", "hexane", "methanol", "ethanol", "isopropanol",
            "iproh", "chloroform", "thf", "dcm", "toluene"
        ).any { activeProtocolText.contains(it) }

        if (usesVolatileSolvent) {
            val ovenSafetyNote = "OVEN SAFETY: Ensure glassware is 100% dry of volatile solvents before placing in a drying oven (residual acetone or organic solvents can flash or spray back and cause burns)."
            mergedWarnings += ovenSafetyNote
            if (mergedDrying.none { it.contains("100% dry of volatile solvents", ignoreCase = true) }) {
                mergedDrying += ovenSafetyNote
            }
        }

        // Universal Check 2: Strong acid / oxidizer buddy rule & bicarbonate neutralization check
        val activeAcidText = buildString {
            draft.steps.forEach { append(it).append(' ') }
            draft.recipes.forEach { append(it).append(' ') }
        }.lowercase()
            .replace("never use hcl", "")
            .replace("never hcl", "")
            .replace("no hcl", "")
            .replace("do not use aqua regia", "")
            .replace("do not use nochromix", "")

        val usesStrongAcid = residue != ResidueType.CHLORIDE_PREP && listOf(
            "hcl", "hno₃", "hno3", "h₂so₄", "h2so4", "aqua regia", "nochromix", "chromic acid"
        ).any { activeAcidText.contains(it) }

        if (usesStrongAcid) {
            mergedWarnings += "BUDDY RULE: Do not perform concentrated acid or oxidizer cleaning alone—work inside a certified fume hood with another trained person nearby."
            if (mergedWaste.none { it.contains("sodium bicarbonate", ignoreCase = true) }) {
                mergedWaste += "Neutralize spent aqueous acids slowly with sodium bicarbonate before authorized sink disposal (except Aqua Regia and Dichromate, which must go strictly to dedicated hazardous waste)."
            }
        }

        return CleaningProtocol(
            residueType = residue,
            labwareType = labware,
            ppeAndSafety = draft.ppe.distinct(),
            criticalWarnings = mergedWarnings.distinct(),
            preTreatment = combinedPreTreatment,
            steps = mergedSteps,
            reagentRecipes = mergedRecipes,
            dryingAndVerification = mergedDrying.distinct(),
            wasteDisposal = mergedWaste.distinct()
        )
    }
}
