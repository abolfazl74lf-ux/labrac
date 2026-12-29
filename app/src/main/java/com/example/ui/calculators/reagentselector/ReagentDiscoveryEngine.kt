package com.example.ui.calculators.reagentselector

import com.example.data.reagents.ChemicalReagent
import com.example.data.reagents.ReagentCategory
import com.example.data.reagents.SyntheticTransformation

/**
 * 100% deterministic, database-backed synthesis discovery engine powering:
 * 1. Exact From → To functional group filtering on Transformations
 * 2. Chemoselectivity filtering (Must React With + Must Leave Untouched) on Reagents
 * 3. Bidirectional reagent/transformation linking via ReagentLinker
 */
object ReagentDiscoveryEngine {

    private data class GroupRule(
        val canonical: String,
        val regex: Regex,
        val excludeRegex: Regex? = null
    )

    private val GROUP_RULES: List<GroupRule> = listOf(
        GroupRule("Acid Chloride", Regex("""\b(?:acid|acyl)\s+(?:chlorides?|halides?|bromides?)\b""")),
        GroupRule("Anhydride", Regex("""\banhydrides?\b""")),
        GroupRule("Aldehyde", Regex("""\baldehydes?\b""")),
        GroupRule("Ketone", Regex("""\bketones?\b""")),
        GroupRule(
            "Carboxylic Acid",
            Regex("""\bcarboxylic\s+acids?\b|\bbenzoic\s+acids?\b|\bacids?\b"""),
            excludeRegex = Regex("""\b(?:acid|acyl)\s+(?:chlorides?|halides?|bromides?)\b|\bacid[- ](?:labile|tolerant|catalyzed|sensitive|media|conditions?)\b|\bsulfonic\s+acids?\b|\bchromic\s+acid\b|\blewis\s+acid\b|\bbrønsted\s+acid\b""")
        ),
        GroupRule(
            "Ester",
            Regex("""\besters?\b|\blactones?\b"""),
            excludeRegex = Regex("""\b(?:silyl|tms|methyl|ethyl|acetate)\s+ether\b""")
        ),
        GroupRule("Amide", Regex("""\bamides?\b""")),
        GroupRule("Nitrile", Regex("""\bnitriles?\b""")),
        GroupRule("Enone", Regex("""\benones?\b|\bunsaturated\s+ketones?\b""")),
        GroupRule("Epoxide", Regex("""\bepoxides?\b|\boxiranes?\b""")),
        GroupRule("Diol", Regex("""\b(?:vicinal\s+|1,2-)?diols?\b|\bglycols?\b""")),
        GroupRule("Tertiary Alcohol", Regex("""\btertiary\s+alcohols?\b|\b3°\s*alcohols?\b""")),
        GroupRule("Secondary Alcohol", Regex("""\bsecondary\s+alcohols?\b|\b2°\s*alcohols?\b""")),
        GroupRule("Primary Alcohol", Regex("""\bprimary\s+alcohols?\b|\b1°\s*alcohols?\b""")),
        GroupRule("Alcohol", Regex("""\balcohols?\b|\bcarbinols?\b""")),
        GroupRule("Thioacetal", Regex("""\bthioacetals?\b|\bthioketals?\b|\bdithianes?\b""")),
        GroupRule(
            "Acetal",
            Regex("""\bacetals?\b|\bketals?\b"""),
            excludeRegex = Regex("""\bthioacetals?\b|\bthioketals?\b""")
        ),
        GroupRule("Silyl Ether", Regex("""\bsilyl\s+ethers?\b|\b(?:tms|tbs|tips|tbdps)\s*ethers?\b""")),
        GroupRule(
            "Ether",
            Regex("""\bethers?\b"""),
            excludeRegex = Regex("""\bsilyl\s+ethers?\b|\b(?:tms|tbs|tips|tbdps)\s*ethers?\b|\bdiethyl\s+ether\b|\bcrown\s+ether\b""")
        ),
        GroupRule("Alkene", Regex("""\balkenes?\b|\bolefins?\b|\bdouble\s+bonds?\b""")),
        GroupRule("Alkyne", Regex("""\balkynes?\b|\btriple\s+bonds?\b""")),
        GroupRule("Alkane", Regex("""\balkanes?\b|\bmethylene\b|\bcyclohexanes?\b""")),
        GroupRule("Aromatic / Benzene", Regex("""\baromatic\b|\bbenzene\b|\barenes?\b|\balkylarenes?\b|\balkylbenzenes?\b""")),
        GroupRule("Aryl Halide", Regex("""\baryl\s+(?:halides?|bromides?|chlorides?|iodides?)\b""")),
        GroupRule("Benzyl Halide", Regex("""\bbenzyl(?:ic)?\s+(?:halides?|bromides?|chlorides?|iodides?)\b""")),
        GroupRule("Halohydrin", Regex("""\bhalohydrins?\b|\bbromohydrins?\b|\bchlorohydrins?\b|\biodohydrins?\b""")),
        GroupRule("Dihalide", Regex("""\bdihalides?\b|\bdibromides?\b|\bdichlorides?\b""")),
        GroupRule(
            "Alkyl Halide",
            Regex("""\balkyl\s+(?:halides?|bromides?|chlorides?|iodides?)\b|\b(?:halides?|bromides?|chlorides?|iodides?)\b"""),
            excludeRegex = Regex("""\baryl\s+(?:halides?|bromides?|chlorides?|iodides?)\b|\bbenzyl(?:ic)?\s+(?:halides?|bromides?|chlorides?|iodides?)\b|\bacyl\s+(?:halides?|chlorides?|bromides?)\b|\bacid\s+(?:chlorides?|halides?|bromides?)\b|\bdihalides?\b|\bdibromides?\b|\bdichlorides?\b""")
        ),
        GroupRule("Imine", Regex("""\bimines?\b|\biminium\b""")),
        GroupRule("Oxime", Regex("""\boximes?\b""")),
        GroupRule("Amine", Regex("""\bamines?\b|\banilines?\b""")),
        GroupRule("Nitro", Regex("""\bnitro(?:arenes?|alkanes?|groups?)?\b""")),
        GroupRule("Azide", Regex("""\bazides?\b""")),
        GroupRule("Phenol", Regex("""\bphenols?\b""")),
        GroupRule("Thiol", Regex("""\bthiols?\b|\bmercaptans?\b""")),
        GroupRule("Sulfonate", Regex("""\btosylates?\b|\bmesylates?\b|\bbrosylates?\b|\bsulfonates?\b""")),
        GroupRule("Sulfonic Acid", Regex("""\bsulfonic\s+acids?\b""")),
        GroupRule("Diazonium", Regex("""\bdiazonium\b""")),
        GroupRule("Cyclopropane", Regex("""\bcyclopropanes?\b""")),
        GroupRule("Enolate", Regex("""\benolates?\b""")),
        GroupRule("Ozonide", Regex("""\bozonides?\b""")),
        GroupRule("Organometallic", Regex("""\bgrignard\b|\borganolithium\b|\br-mg\b|\br-li\b|\bgilman\b""")),
        GroupRule("Protecting Group", Regex("""\bprotect(?:ing|ive)\s+groups?\b|\bacetals?\b|\bsilyl\s+ethers?\b|\btrityl\b|\btbs\b|\bboc\b"""))
    )

    // Curated display order for clean dropdown scanning
    private val PREFERRED_ORDER: List<String> = listOf(
        "Aldehyde", "Ketone", "Carboxylic Acid", "Ester", "Acid Chloride", "Anhydride", "Amide",
        "Alcohol", "Primary Alcohol", "Secondary Alcohol", "Tertiary Alcohol", "Diol", "Phenol",
        "Alkene", "Alkyne", "Alkane", "Enone", "Epoxide", "Ether", "Acetal", "Thioacetal", "Silyl Ether",
        "Alkyl Halide", "Aryl Halide", "Benzyl Halide", "Dihalide", "Halohydrin",
        "Aromatic / Benzene", "Amine", "Imine", "Oxime", "Nitrile", "Nitro", "Azide", "Diazonium",
        "Thiol", "Sulfonate", "Sulfonic Acid", "Cyclopropane", "Enolate", "Ozonide",
        "Organometallic", "Protecting Group"
    )

    private fun sortCanonical(groups: Set<String>): List<String> =
        groups.sortedWith(compareBy({ val idx = PREFERRED_ORDER.indexOf(it); if (idx >= 0) idx else Int.MAX_VALUE }, { it }))

    /**
     * Extracts exact canonical functional group tags from a raw string while avoiding
     * substring false positives (e.g., "acid chloride" will NOT match "Carboxylic Acid").
     */
    fun extractCanonicalGroups(raw: String): Set<String> {
        if (raw.isBlank()) return emptySet()
        val lower = raw.lowercase()
        val found = mutableSetOf<String>()

        for (rule in GROUP_RULES) {
            val cleaned = if (rule.excludeRegex != null) {
                rule.excludeRegex.replace(lower, " ")
            } else {
                lower
            }
            if (rule.regex.containsMatchIn(cleaned)) {
                found.add(rule.canonical)
            }
        }

        // Clean parent rollups: Primary/Secondary/Tertiary Alcohol also belong to "Alcohol"
        // so selecting "Alcohol" returns all alcohol reactions/reagents reliably.
        if ("Primary Alcohol" in found || "Secondary Alcohol" in found || "Tertiary Alcohol" in found) {
            found.add("Alcohol")
        }
        // Generic "Carbonyl" in database strings matches Aldehyde & Ketone when paired cleanly
        if (Regex("""\bcarbonyls?\b""").containsMatchIn(lower) && "Aldehyde" !in found && "Ketone" !in found) {
            found.add("Aldehyde")
            found.add("Ketone")
        }

        return found
    }

    /** True if an individual chip description semantically matches the chosen canonical filter group. */
    fun chipMatchesGroup(chipText: String, canonicalGroup: String): Boolean {
        return canonicalGroup in extractCanonicalGroups(chipText)
    }

    // --- Transformations: Exact From -> To Discovery ---

    fun availableSourceGroups(transformations: List<SyntheticTransformation>): List<String> {
        val all = mutableSetOf<String>()
        transformations.forEach { all.addAll(extractCanonicalGroups(it.sourceFunctionalGroup)) }
        return sortCanonical(all)
    }

    fun reachableTargetGroups(
        transformations: List<SyntheticTransformation>,
        fromGroup: String?
    ): List<String> {
        val filtered = if (fromGroup == null) {
            transformations
        } else {
            transformations.filter { fromGroup in extractCanonicalGroups(it.sourceFunctionalGroup) }
        }
        val all = mutableSetOf<String>()
        filtered.forEach { all.addAll(extractCanonicalGroups(it.targetFunctionalGroup)) }
        return sortCanonical(all)
    }

    fun filterTransformations(
        transformations: List<SyntheticTransformation>,
        selectedCategory: String?,
        fromGroup: String?,
        toGroup: String?
    ): List<SyntheticTransformation> {
        return transformations.filter { tx ->
            val catOk = selectedCategory == null ||
                tx.title.contains(selectedCategory, ignoreCase = true) ||
                tx.description.contains(selectedCategory, ignoreCase = true)
            val fromOk = fromGroup == null || fromGroup in extractCanonicalGroups(tx.sourceFunctionalGroup)
            val toOk = toGroup == null || toGroup in extractCanonicalGroups(tx.targetFunctionalGroup)
            catOk && fromOk && toOk
        }
    }

    // --- Reagents: Chemoselectivity Filtering ---

    fun availableCompatibleGroups(reagents: List<ChemicalReagent>): List<String> {
        val all = mutableSetOf<String>()
        reagents.forEach { r ->
            r.compatibleTargetGroups.forEach { all.addAll(extractCanonicalGroups(it)) }
        }
        return sortCanonical(all)
    }

    fun availableUnreactiveGroups(reagents: List<ChemicalReagent>): List<String> {
        val all = mutableSetOf<String>()
        reagents.forEach { r ->
            r.unreactiveGroups.forEach { all.addAll(extractCanonicalGroups(it)) }
        }
        return sortCanonical(all)
    }

    fun filterReagentsByChemoselectivity(
        reagents: List<ChemicalReagent>,
        mustReactWith: String?,
        mustLeaveUntouched: String?
    ): List<ChemicalReagent> {
        return reagents.filter { reagent ->
            val reactOk = mustReactWith == null ||
                reagent.compatibleTargetGroups.any { chipMatchesGroup(it, mustReactWith) }
            val unreactOk = mustLeaveUntouched == null ||
                reagent.unreactiveGroups.any { chipMatchesGroup(it, mustLeaveUntouched) }
            reactOk && unreactOk
        }
    }
}

/**
 * Bidirectional linker connecting Transformation reagent references to full Reagent profiles
 * and vice versa.
 */
object ReagentLinker {

    private val COMMON_ALIASES: Map<String, String> = mapOf(
        "lah" to "lialh4",
        "lialh4" to "lialh4",
        "nabh4" to "nabh4",
        "nabh3cn" to "nabh3cn",
        "stab" to "stab",
        "dibal" to "dibal-h",
        "dibal-h" to "dibal-h",
        "dibalh" to "dibal-h",
        "dmp" to "dmp",
        "dess-martin" to "dmp",
        "mcpba" to "mcpba",
        "pcc" to "pcc",
        "swern" to "swern",
        "jones" to "jones",
        "tscl" to "tscl",
        "mscl" to "mscl",
        "socl2" to "socl2",
        "sobr2" to "sobr2",
        "pbr3" to "pbr3",
        "pcl3" to "pcl3",
        "pcl5" to "pcl5",
        "tbaf" to "tbaf",
        "tmscl" to "tmscl",
        "tbscl" to "tbscl",
        "ac2o" to "ac2o",
        "dcc" to "dcc",
        "nbs" to "nbs",
        "aibn" to "aibn",
        "lda" to "lda",
        "nah" to "nah",
        "grignard" to "grignard",
        "organolithium" to "organolithium",
        "wittig" to "wittig"
    )

    private fun normalize(raw: String): String = raw
        .lowercase()
        .replace('₀', '0').replace('₁', '1').replace('₂', '2').replace('₃', '3').replace('₄', '4')
        .replace('₅', '5').replace('₆', '6').replace('₇', '7').replace('₈', '8').replace('₉', '9')
        .replace('⁺', '+').replace('⁻', '-')
        .replace(Regex("""\s+"""), "")
        .trim()

    fun findMatchingReagent(
        reagentNameOrFormula: String,
        allReagents: List<ChemicalReagent>
    ): ChemicalReagent? {
        if (reagentNameOrFormula.isBlank()) return null
        val key = reagentNameOrFormula.trim().lowercase()
        val norm = normalize(reagentNameOrFormula)

        // 1. Exact ID match
        allReagents.firstOrNull { it.id.equals(key, ignoreCase = true) }?.let { return it }

        // 2. Alias lookup
        val aliasId = COMMON_ALIASES[key] ?: COMMON_ALIASES[norm]
        if (aliasId != null) {
            allReagents.firstOrNull { it.id.equals(aliasId, ignoreCase = true) }?.let { return it }
        }

        // 3. Normalized formula match
        allReagents.firstOrNull { normalize(it.formula) == norm }?.let { return it }

        // 4. Normalized common name or reagent name match
        allReagents.firstOrNull {
            it.commonName != null && normalize(it.commonName) == norm
        }?.let { return it }

        allReagents.firstOrNull {
            normalize(it.name) == norm || normalize(it.name.substringBefore(" (")) == norm
        }?.let { return it }

        return null
    }

    /** Reverse link: returns all curated transformations referencing this reagent. */
    fun findTransformationsUsingReagent(
        reagent: ChemicalReagent,
        allTransformations: List<SyntheticTransformation>
    ): List<SyntheticTransformation> {
        return allTransformations.filter { tx ->
            tx.recommendedReagents.any { choice ->
                choice.reagentId.equals(reagent.id, ignoreCase = true)
            }
        }
    }
}
