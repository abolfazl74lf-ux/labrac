package com.example.ui.calculators.synthesisexplorer

/**
 * Part 1 of LabRAC's Textbook-Accurate Reactivity Rulebook:
 * Oxygen & Carbonyl site recommendations tagged with [ReagentCompatibilityClass]
 * for whole-molecule chemoselectivity cross-checking (Step 8).
 */
object CarbonylOxygenRules {

    fun rulesForGroup(
        group: DetectedFunctionalGroup,
        electronicReport: ElectronicAnalysisReport
    ): List<AdvisoryReactionOption> {
        val isConjugatedCarbonyl = group.anchorAtomId in electronicReport.conjugatedCarbonylAtomIds
        return when (group.type) {
            FunctionalGroupType.ALDEHYDE -> aldehydeRules(isConjugatedCarbonyl)
            FunctionalGroupType.KETONE -> if (isConjugatedCarbonyl) enoneRules() else standardKetoneRules()
            FunctionalGroupType.CARBOXYLIC_ACID -> carboxylicAcidRules()
            FunctionalGroupType.ESTER, FunctionalGroupType.LACTONE, FunctionalGroupType.PHENYL_ESTER -> esterRules(group)
            FunctionalGroupType.ACYL_HALIDE -> acylHalideRules()
            FunctionalGroupType.ANHYDRIDE -> anhydrideRules()
            FunctionalGroupType.PRIMARY_ALCOHOL -> primaryAlcoholRules(group)
            FunctionalGroupType.SECONDARY_ALCOHOL -> secondaryAlcoholRules(group)
            FunctionalGroupType.TERTIARY_ALCOHOL -> tertiaryAlcoholRules()
            FunctionalGroupType.PHENOL -> phenolRules()
            FunctionalGroupType.EPOXIDE -> epoxideRules()
            FunctionalGroupType.ACETAL, FunctionalGroupType.KETAL,
            FunctionalGroupType.HEMIACETAL, FunctionalGroupType.HEMIKETAL -> acetalRules(group)
            FunctionalGroupType.ARYL_ETHER -> arylEtherRules()
            FunctionalGroupType.DIALKYL_ETHER, FunctionalGroupType.CYCLIC_ETHER -> dialkylEtherRules()
            FunctionalGroupType.VINYL_ETHER -> vinylEtherRules()
            FunctionalGroupType.SILYL_ETHER -> silylEtherRules()
            FunctionalGroupType.CARBAMATE -> carbamateRules()
            FunctionalGroupType.CARBONATE -> carbonateRules()
            FunctionalGroupType.UREA -> ureaRules()
            FunctionalGroupType.THIOESTER -> thioesterRules()
            FunctionalGroupType.PEROXIDE, FunctionalGroupType.HYDROPEROXIDE -> peroxideRules()
            FunctionalGroupType.ENOL -> enolRules()
            else -> emptyList()
        }
    }

    private fun aldehydeRules(isEnal: Boolean): List<AdvisoryReactionOption> = buildList {
        if (isEnal) {
            add(
                AdvisoryReactionOption(
                    id = "enal_luche",
                    title = "Selective 1,2-Reduction (Luche) → Allylic 1° Alcohol",
                    productSummary = "Allylic 1° Alcohol",
                    primaryReagent = "NaBH₄ / CeCl₃·7H₂O",
                    conditions = "MeOH, 0 °C",
                    alternativeReagents = listOf("DIBAL-H (1 eq., −78 °C)"),
                    mechanismTag = "1,2-Nucleophilic Addition",
                    regioOrStereoNote = "Hard Ce³⁺ coordinates carbonyl O and suppresses conjugate 1,4-reduction.",
                    compatibilityClass = ReagentCompatibilityClass.LUCHE_NABH4_CECL3,
                    linkedReagentKeywords = listOf("nabh4", "cecl3", "luche")
                )
            )
        }
        add(
            AdvisoryReactionOption(
                id = "ald_nabh4",
                title = "Reduction → 1° Alcohol",
                productSummary = "1° Alcohol",
                primaryReagent = "NaBH₄",
                conditions = "MeOH or EtOH, 0 °C → rt",
                alternativeReagents = listOf("LiAlH₄ / dry THF"),
                mechanismTag = "Nucleophilic Addition",
                regioOrStereoNote = if (isEnal) "Can give partial 1,4-reduction on conjugated enals; prefer Luche conditions." else "Mild, chemoselective hydride reduction; tolerates esters, amides, and alkenes.",
                compatibilityClass = ReagentCompatibilityClass.MILD_HYDRIDE_NABH4,
                intrinsicFeasibility = if (isEnal) FeasibilityLevel.CONDITIONAL else FeasibilityLevel.FAVORED,
                linkedReagentKeywords = listOf("nabh4", "sodium borohydride")
            )
        )
        add(
            AdvisoryReactionOption(
                id = "ald_pinnick",
                title = "Mild Oxidation (Pinnick) → Carboxylic Acid",
                productSummary = "Carboxylic Acid",
                primaryReagent = "NaClO₂, NaH₂PO₄, 2-methyl-2-butene",
                conditions = "t-BuOH / H₂O, rt",
                alternativeReagents = listOf("Jones (CrO₃ / H₂SO₄)", "Tollens (Ag₂O / NH₄OH)"),
                mechanismTag = "Oxidation",
                regioOrStereoNote = "Gold-standard mild aldehyde oxidation; preserves sensitive alcohols and alkenes.",
                compatibilityClass = ReagentCompatibilityClass.MILD_OXIDANT_DMP_SWERN,
                linkedReagentKeywords = listOf("naclo2", "pinnick", "jones", "cro3", "tollens")
            )
        )
        add(
            AdvisoryReactionOption(
                id = "ald_grignard",
                title = "Grignard Addition → 2° Alcohol",
                productSummary = "2° Alcohol",
                primaryReagent = "1) RMgBr  2) H₃O⁺",
                conditions = "Dry Et₂O or THF, 0 °C → rt",
                alternativeReagents = listOf("RLi / THF, −78 °C"),
                mechanismTag = "Nucleophilic Addition (C–C)",
                regioOrStereoNote = "Forms a new C–C bond; requires strictly anhydrous, aprotic solvent.",
                compatibilityClass = ReagentCompatibilityClass.ORGANOMETALLIC_GRIGNARD,
                linkedReagentKeywords = listOf("rmgbr", "grignard", "rli")
            )
        )
        add(
            AdvisoryReactionOption(
                id = "ald_wittig",
                title = "Wittig Olefination → Alkene",
                productSummary = "Alkene (C=C)",
                primaryReagent = "Ph₃P=CHR (Phosphorus Ylide)",
                conditions = "Dry THF or DMSO, 0 °C → rt",
                alternativeReagents = listOf("Horner–Wadsworth–Emmons (for E-enoates)"),
                mechanismTag = "Olefination",
                regioOrStereoNote = "Unstabilized ylides favor Z-alkenes; stabilized ylides favor E-alkenes.",
                compatibilityClass = ReagentCompatibilityClass.WITTIG_YLIDE,
                linkedReagentKeywords = listOf("wittig", "ph3p")
            )
        )
        add(
            AdvisoryReactionOption(
                id = "ald_red_amin",
                title = "Reductive Amination → Amine",
                productSummary = "2° / 3° Amine",
                primaryReagent = "R'NH₂, NaBH₃CN, cat. AcOH",
                conditions = "MeOH or DCE, rt (pH 5–6)",
                alternativeReagents = listOf("NaBH(OAc)₃ / DCE"),
                mechanismTag = "Imine Formation + Reduction",
                regioOrStereoNote = "One-pot C–N bond formation without over-alkylation.",
                compatibilityClass = ReagentCompatibilityClass.NEUTRAL_CONDENSATION,
                linkedReagentKeywords = listOf("nabh3cn", "nabh(oac)3", "reductive amination")
            )
        )
        add(
            AdvisoryReactionOption(
                id = "ald_acetal",
                title = "Acetal Protection → Cyclic Acetal",
                productSummary = "1,3-Dioxolane Acetal",
                primaryReagent = "HOCH₂CH₂OH, cat. TsOH",
                conditions = "Toluene, Dean–Stark reflux (−H₂O)",
                alternativeReagents = listOf("HC(OMe)₃, TsOH / MeOH"),
                mechanismTag = "Acid-Catalyzed Protection",
                regioOrStereoNote = "Masks aldehyde selectively against bases, hydrides, and Grignard reagents.",
                compatibilityClass = ReagentCompatibilityClass.STRONG_ACID_H2SO4,
                linkedReagentKeywords = listOf("tsoh", "ethylene glycol", "acetal")
            )
        )
    }

    private fun enoneRules(): List<AdvisoryReactionOption> = listOf(
        AdvisoryReactionOption(
            id = "enone_luche",
            title = "Selective 1,2-Reduction (Luche) → Allylic 2° Alcohol",
            productSummary = "Allylic 2° Alcohol",
            primaryReagent = "NaBH₄ / CeCl₃·7H₂O",
            conditions = "MeOH, 0 °C",
            alternativeReagents = listOf("DIBAL-H, THF, −78 °C"),
            mechanismTag = "1,2-Nucleophilic Addition",
            regioOrStereoNote = "CeCl₃ hardens the carbonyl and suppresses 1,4-conjugate reduction cleanly.",
            compatibilityClass = ReagentCompatibilityClass.LUCHE_NABH4_CECL3,
            linkedReagentKeywords = listOf("nabh4", "cecl3", "luche")
        ),
        AdvisoryReactionOption(
            id = "enone_nabh4_mix",
            title = "Unmodified NaBH₄ Reduction (1,2 / 1,4 Mixture)",
            productSummary = "Mixture: Allylic & Saturated Alcohol",
            primaryReagent = "NaBH₄",
            conditions = "MeOH, 0 °C",
            mechanismTag = "Competing 1,2 / 1,4 Addition",
            regioOrStereoNote = "Without CeCl₃, enones frequently yield a mixture of 1,2- and 1,4-reduction products.",
            compatibilityClass = ReagentCompatibilityClass.MILD_HYDRIDE_NABH4,
            intrinsicFeasibility = FeasibilityLevel.CONDITIONAL,
            intrinsicNote = "Prefer Luche conditions (NaBH₄ / CeCl₃) for clean 1,2-selectivity.",
            linkedReagentKeywords = listOf("nabh4")
        ),
        AdvisoryReactionOption(
            id = "enone_gilman",
            title = "1,4-Conjugate Addition (Gilman Cuprate)",
            productSummary = "β-Substituted Ketone",
            primaryReagent = "1) R₂CuLi  2) H₃O⁺",
            conditions = "Dry Et₂O / THF, −78 °C → 0 °C",
            alternativeReagents = listOf("RMgBr / cat. CuI"),
            mechanismTag = "1,4-Conjugate Addition",
            regioOrStereoNote = "Soft organocuprate attacks the β-carbon cleanly, preserving the ketone carbonyl.",
            compatibilityClass = ReagentCompatibilityClass.GILMAN_CUPRATE,
            linkedReagentKeywords = listOf("r2culi", "gilman", "cuprate")
        ),
        AdvisoryReactionOption(
            id = "enone_epox",
            title = "Nucleophilic Epoxidation → α,β-Epoxy Ketone",
            productSummary = "α,β-Epoxy Ketone",
            primaryReagent = "H₂O₂ / NaOH",
            conditions = "MeOH / H₂O, 0 °C → rt",
            alternativeReagents = listOf("t-BuOOH / DBU"),
            mechanismTag = "Weitz–Scheffer Epoxidation",
            regioOrStereoNote = "Electron-deficient enone alkene reacts with nucleophilic HOO⁻ (unlike mCPBA, which prefers electron-rich alkenes).",
            compatibilityClass = ReagentCompatibilityClass.NUCLEOPHILIC_EPOXIDATION_H2O2_OH,
            linkedReagentKeywords = listOf("h2o2", "naoh", "epoxidation")
        ),
        AdvisoryReactionOption(
            id = "enone_grignard",
            title = "Grignard 1,2-Addition → Allylic 3° Alcohol",
            productSummary = "Allylic 3° Alcohol",
            primaryReagent = "1) RMgBr  2) H₃O⁺",
            conditions = "Dry Et₂O / THF, −78 °C → 0 °C",
            alternativeReagents = listOf("RLi (higher 1,2-selectivity)"),
            mechanismTag = "1,2-Nucleophilic Addition",
            regioOrStereoNote = "Hard RLi/RMgBr favor 1,2-attack, though bulky substituents can increase competing 1,4-addition.",
            compatibilityClass = ReagentCompatibilityClass.ORGANOMETALLIC_GRIGNARD,
            intrinsicFeasibility = FeasibilityLevel.CONDITIONAL,
            intrinsicNote = "Add CeCl₃ or use RLi for cleanest 1,2-selectivity.",
            linkedReagentKeywords = listOf("rmgbr", "rli", "grignard")
        ),
        AdvisoryReactionOption(
            id = "enone_acetal",
            title = "Ketal Protection → Cyclic Ketal",
            productSummary = "1,3-Dioxolane Ketal",
            primaryReagent = "HOCH₂CH₂OH, cat. TsOH",
            conditions = "Toluene, Dean–Stark reflux",
            mechanismTag = "Acid-Catalyzed Protection",
            regioOrStereoNote = "Double bond often migrates out of conjugation under acidic ketalization; verify regioisomer.",
            compatibilityClass = ReagentCompatibilityClass.STRONG_ACID_H2SO4,
            intrinsicFeasibility = FeasibilityLevel.CONDITIONAL,
            linkedReagentKeywords = listOf("tsoh", "ethylene glycol")
        )
    )

    private fun standardKetoneRules(): List<AdvisoryReactionOption> = listOf(
        AdvisoryReactionOption(
            id = "ketone_nabh4",
            title = "Reduction → 2° Alcohol",
            productSummary = "2° Alcohol",
            primaryReagent = "NaBH₄",
            conditions = "MeOH or EtOH, 0 °C → rt",
            alternativeReagents = listOf("LiAlH₄ / dry THF"),
            mechanismTag = "Nucleophilic Addition",
            regioOrStereoNote = "Mild and chemoselective; leaves esters, amides, and alkenes untouched.",
            compatibilityClass = ReagentCompatibilityClass.MILD_HYDRIDE_NABH4,
            linkedReagentKeywords = listOf("nabh4", "sodium borohydride")
        ),
        AdvisoryReactionOption(
            id = "ketone_lah",
            title = "Strong Hydride Reduction (LiAlH₄) → 2° Alcohol",
            productSummary = "2° Alcohol",
            primaryReagent = "1) LiAlH₄  2) H₃O⁺",
            conditions = "Dry THF or Et₂O, 0 °C → rt",
            mechanismTag = "Strong Hydride Reduction",
            regioOrStereoNote = "Non-selective strong hydride; also reduces esters, carboxylic acids, amides, and nitriles.",
            compatibilityClass = ReagentCompatibilityClass.STRONG_HYDRIDE_LAH,
            linkedReagentKeywords = listOf("lialh4", "lah")
        ),
        AdvisoryReactionOption(
            id = "ketone_grignard",
            title = "Grignard Addition → 3° Alcohol",
            productSummary = "3° Alcohol",
            primaryReagent = "1) RMgBr  2) H₃O⁺",
            conditions = "Dry Et₂O or THF, 0 °C → rt",
            alternativeReagents = listOf("RLi / THF, −78 °C"),
            mechanismTag = "Nucleophilic Addition (C–C)",
            regioOrStereoNote = "Requires strictly dry aprotic solvent; incompatible with free –OH, –NH, or –COOH.",
            compatibilityClass = ReagentCompatibilityClass.ORGANOMETALLIC_GRIGNARD,
            linkedReagentKeywords = listOf("rmgbr", "grignard", "rli")
        ),
        AdvisoryReactionOption(
            id = "ketone_wittig",
            title = "Wittig Olefination → Alkene",
            productSummary = "Substituted Alkene",
            primaryReagent = "Ph₃P=CHR",
            conditions = "Dry THF, 0 °C → reflux",
            mechanismTag = "Olefination",
            regioOrStereoNote = "Converts C=O directly to C=C with complete positional certainty.",
            compatibilityClass = ReagentCompatibilityClass.WITTIG_YLIDE,
            linkedReagentKeywords = listOf("wittig", "ph3p")
        ),
        AdvisoryReactionOption(
            id = "ketone_baeyer_villiger",
            title = "Baeyer–Villiger Oxidation → Ester / Lactone",
            productSummary = "Ester (or Cyclic Lactone)",
            primaryReagent = "mCPBA",
            conditions = "DCM, 0 °C → rt",
            alternativeReagents = listOf("CF₃CO₃H", "H₂O₂ / AcOH"),
            mechanismTag = "Oxidative Rearrangement",
            regioOrStereoNote = "Oxygen inserts on the side of the group with higher migratory aptitude: H > 3° > 2° ≈ Ph > 1° > Me.",
            compatibilityClass = ReagentCompatibilityClass.ELECTROPHILIC_PERACID_MCPBA,
            linkedReagentKeywords = listOf("mcpba", "baeyer")
        ),
        AdvisoryReactionOption(
            id = "ketone_red_amin",
            title = "Reductive Amination → 2° / 3° Amine",
            productSummary = "Amine",
            primaryReagent = "R'NH₂, NaBH₃CN, cat. AcOH",
            conditions = "MeOH or DCE, rt",
            alternativeReagents = listOf("NaBH(OAc)₃ / DCE"),
            mechanismTag = "Imine Formation + Reduction",
            compatibilityClass = ReagentCompatibilityClass.NEUTRAL_CONDENSATION,
            linkedReagentKeywords = listOf("nabh3cn", "nabh(oac)3")
        ),
        AdvisoryReactionOption(
            id = "ketone_oxime",
            title = "Oxime / Hydrazone Formation",
            productSummary = "Oxime (C=N–OH)",
            primaryReagent = "NH₂OH·HCl, NaOAc",
            conditions = "EtOH / H₂O, reflux",
            alternativeReagents = listOf("RNHNH₂ (Hydrazone)"),
            mechanismTag = "Nucleophilic Condensation",
            compatibilityClass = ReagentCompatibilityClass.NEUTRAL_CONDENSATION,
            linkedReagentKeywords = listOf("nh2oh", "hydroxylamine", "oxime")
        ),
        AdvisoryReactionOption(
            id = "ketone_deox",
            title = "Complete Deoxygenation → Methylene (–CH₂–)",
            productSummary = "Alkane / Methylene",
            primaryReagent = "NH₂NH₂, KOH (Wolff–Kishner)",
            conditions = "Ethylene glycol, 180–200 °C",
            alternativeReagents = listOf("Zn(Hg), conc. HCl (Clemmensen)"),
            mechanismTag = "Deoxygenation",
            regioOrStereoNote = "Choose Wolff–Kishner for acid-sensitive substrates, Clemmensen for base-sensitive substrates.",
            compatibilityClass = ReagentCompatibilityClass.STRONG_BASE_LDA,
            linkedReagentKeywords = listOf("wolff", "clemmensen", "hydrazine")
        ),
        AdvisoryReactionOption(
            id = "ketone_ketal",
            title = "Ketal Protection → 1,3-Dioxolane",
            productSummary = "Cyclic Ketal",
            primaryReagent = "HOCH₂CH₂OH, cat. TsOH",
            conditions = "Toluene, Dean–Stark reflux",
            mechanismTag = "Acid-Catalyzed Protection",
            regioOrStereoNote = "Inert to bases, hydrides, and Grignards; cleaved with aqueous H₃O⁺.",
            compatibilityClass = ReagentCompatibilityClass.STRONG_ACID_H2SO4,
            linkedReagentKeywords = listOf("tsoh", "ethylene glycol")
        )
    )

    private fun carboxylicAcidRules(): List<AdvisoryReactionOption> = listOf(
        AdvisoryReactionOption(
            id = "acid_fischer",
            title = "Fischer Esterification → Ester",
            productSummary = "Ester (R–COOR')",
            primaryReagent = "R'OH, cat. H₂SO₄",
            conditions = "Excess R'OH, reflux (−H₂O)",
            alternativeReagents = listOf("TMSCHN₂ (for Methyl Ester)"),
            mechanismTag = "Acyl Substitution",
            regioOrStereoNote = "Equilibrium-driven; use excess alcohol or Dean–Stark trap.",
            compatibilityClass = ReagentCompatibilityClass.STRONG_ACID_H2SO4,
            linkedReagentKeywords = listOf("h2so4", "fischer")
        ),
        AdvisoryReactionOption(
            id = "acid_edc",
            title = "Mild Coupling → Ester or Amide",
            productSummary = "Ester / Amide",
            primaryReagent = "EDC·HCl (or DCC), DMAP / HOBt",
            conditions = "Dry DCM or DMF, rt",
            alternativeReagents = listOf("HATU, DIPEA (peptides)"),
            mechanismTag = "Carbodiimide Coupling",
            regioOrStereoNote = "Mild, neutral conditions ideal for sensitive, polyfunctional molecules.",
            compatibilityClass = ReagentCompatibilityClass.COUPLING_DCC_EDC,
            linkedReagentKeywords = listOf("edc", "dcc", "dmap", "hatu")
        ),
        AdvisoryReactionOption(
            id = "acid_socl2",
            title = "Acyl Chloride Formation → R–COCl",
            productSummary = "Acid Chloride",
            primaryReagent = "SOCl₂ (or (COCl)₂, cat. DMF)",
            conditions = "Dry DCM, 0 °C → reflux",
            mechanismTag = "Nucleophilic Acyl Substitution",
            regioOrStereoNote = "Activates carboxylic acid into a highly reactive electrophile for amides, esters, or Friedel–Crafts.",
            compatibilityClass = ReagentCompatibilityClass.HALOGENATING_SOCL2_PBR3,
            linkedReagentKeywords = listOf("socl2", "oxalyl chloride", "cocl")
        ),
        AdvisoryReactionOption(
            id = "acid_lah",
            title = "Full Reduction → 1° Alcohol",
            productSummary = "1° Alcohol",
            primaryReagent = "1) LiAlH₄  2) H₃O⁺",
            conditions = "Dry THF, 0 °C → reflux",
            alternativeReagents = listOf("BH₃·THF (chemoselective over esters & NO₂!)"),
            mechanismTag = "Strong Hydride Reduction",
            regioOrStereoNote = "BH₃·THF reduces –COOH selectively even in the presence of esters, nitro, and halide groups.",
            compatibilityClass = ReagentCompatibilityClass.STRONG_HYDRIDE_LAH,
            linkedReagentKeywords = listOf("lialh4", "bh3", "borane")
        ),
        AdvisoryReactionOption(
            id = "acid_nabh4_blocked",
            title = "NaBH₄ Reduction (No Reaction)",
            productSummary = "No Reaction — Unreduced –COOH",
            primaryReagent = "NaBH₄",
            conditions = "MeOH / EtOH, rt",
            mechanismTag = "Unreactive / Acid–Base Only",
            regioOrStereoNote = "NaBH₄ does NOT reduce carboxylic acids (deprotonates to unreactive carboxylate R–COO⁻). Use LiAlH₄ or BH₃·THF.",
            compatibilityClass = ReagentCompatibilityClass.MILD_HYDRIDE_NABH4,
            intrinsicFeasibility = FeasibilityLevel.UNFAVORABLE_BLOCKED,
            intrinsicNote = "Carboxylic acids are NOT reduced by NaBH₄.",
            linkedReagentKeywords = listOf("nabh4")
        )
    )

    private fun esterRules(group: DetectedFunctionalGroup): List<AdvisoryReactionOption> = listOf(
        AdvisoryReactionOption(
            id = "ester_lah",
            title = "Full Reduction → 1° Alcohol",
            productSummary = if (group.type == FunctionalGroupType.LACTONE) "Diol" else "1° Alcohol (+ R'OH)",
            primaryReagent = "1) LiAlH₄  2) H₃O⁺",
            conditions = "Dry THF or Et₂O, 0 °C → rt",
            alternativeReagents = listOf("LiBH₄ (mild ester reduction)"),
            mechanismTag = "Strong Hydride Reduction",
            compatibilityClass = ReagentCompatibilityClass.STRONG_HYDRIDE_LAH,
            linkedReagentKeywords = listOf("lialh4", "libh4")
        ),
        AdvisoryReactionOption(
            id = "ester_dibal",
            title = "Partial Reduction → Aldehyde",
            productSummary = if (group.type == FunctionalGroupType.LACTONE) "Lactol (Hemiacetal)" else "Aldehyde",
            primaryReagent = "DIBAL-H (1.0 eq.)",
            conditions = "Dry toluene or DCM, −78 °C",
            mechanismTag = "Controlled Hydride Reduction",
            regioOrStereoNote = "Low temperature locks the tetrahedral intermediate until acidic quench, stopping cleanly at the aldehyde.",
            compatibilityClass = ReagentCompatibilityClass.PARTIAL_HYDRIDE_DIBAL,
            linkedReagentKeywords = listOf("dibal")
        ),
        AdvisoryReactionOption(
            id = "ester_grignard",
            title = "Grignard Addition (2 eq.) → 3° Alcohol",
            productSummary = "Symmetric 3° Alcohol",
            primaryReagent = "1) 2 eq. RMgBr  2) H₃O⁺",
            conditions = "Dry Et₂O / THF, 0 °C → rt",
            mechanismTag = "Double Addition (C–C)",
            regioOrStereoNote = "Intermediate ketone is more reactive than the ester, so addition occurs twice.",
            compatibilityClass = ReagentCompatibilityClass.ORGANOMETALLIC_GRIGNARD,
            linkedReagentKeywords = listOf("rmgbr", "grignard")
        ),
        AdvisoryReactionOption(
            id = "ester_saponify",
            title = "Saponification → Carboxylic Acid",
            productSummary = if (group.type == FunctionalGroupType.LACTONE) "Hydroxy Carboxylic Acid" else "Carboxylic Acid",
            primaryReagent = "1) NaOH (or LiOH)  2) H₃O⁺",
            conditions = "THF / MeOH / H₂O, rt → 60 °C",
            mechanismTag = "Base Hydrolysis",
            regioOrStereoNote = "Irreversible deprotonation drives hydrolysis to completion; LiOH is mildest for chiral esters.",
            compatibilityClass = ReagentCompatibilityClass.MILD_BASE_K2CO3,
            linkedReagentKeywords = listOf("naoh", "lioh", "saponification")
        ),
        AdvisoryReactionOption(
            id = "ester_aminolysis",
            title = "Aminolysis → Amide",
            productSummary = "Amide (R–CONR'₂)",
            primaryReagent = "R'NH₂, AlMe₃ (or neat Δ)",
            conditions = "Dry toluene / DCM, 0 °C → reflux",
            mechanismTag = "Acyl Substitution",
            compatibilityClass = ReagentCompatibilityClass.LEWIS_ACID_ALCL3,
            linkedReagentKeywords = listOf("alme3", "amine", "amide")
        )
    )

    private fun acylHalideRules(): List<AdvisoryReactionOption> = listOf(
        AdvisoryReactionOption(
            id = "acyl_alcoholysis",
            title = "Alcoholysis → Ester",
            productSummary = "Ester (R–COOR')",
            primaryReagent = "R'OH, Et₃N or Pyridine",
            conditions = "Dry DCM, 0 °C → rt",
            mechanismTag = "Acyl Substitution",
            regioOrStereoNote = "Rapid and irreversible; base scavenges liberated HCl.",
            compatibilityClass = ReagentCompatibilityClass.ACYLATING_AC2O_PY,
            linkedReagentKeywords = listOf("pyridine", "et3n", "dmap")
        ),
        AdvisoryReactionOption(
            id = "acyl_aminolysis",
            title = "Aminolysis → Amide",
            productSummary = "Amide (R–CONR'₂)",
            primaryReagent = "R'NH₂, Et₃N (or 2 eq. R'NH₂)",
            conditions = "Dry DCM, 0 °C → rt",
            mechanismTag = "Acyl Substitution",
            compatibilityClass = ReagentCompatibilityClass.ACYLATING_AC2O_PY,
            linkedReagentKeywords = listOf("et3n", "amine")
        ),
        AdvisoryReactionOption(
            id = "acyl_partial_red",
            title = "Controlled Reduction → Aldehyde",
            productSummary = "Aldehyde",
            primaryReagent = "LiAlH(O-tBu)₃",
            conditions = "Dry THF, −78 °C",
            alternativeReagents = listOf("H₂ / Pd-BaSO₄ (Rosenmund)"),
            mechanismTag = "Sterically Hindered Reduction",
            regioOrStereoNote = "Bulky alkoxyhydride stops cleanly at the aldehyde without over-reduction.",
            compatibilityClass = ReagentCompatibilityClass.PARTIAL_HYDRIDE_DIBAL,
            linkedReagentKeywords = listOf("lialh", "rosenmund")
        ),
        AdvisoryReactionOption(
            id = "acyl_gilman",
            title = "Gilman Cuprate → Ketone",
            productSummary = "Ketone (R–CO–R')",
            primaryReagent = "R'₂CuLi",
            conditions = "Dry Et₂O / THF, −78 °C",
            mechanismTag = "Acyl Substitution (C–C)",
            regioOrStereoNote = "Unlike Grignard reagents, cuprates stop cleanly at the ketone without forming 3° alcohol.",
            compatibilityClass = ReagentCompatibilityClass.GILMAN_CUPRATE,
            linkedReagentKeywords = listOf("r2culi", "gilman", "cuprate")
        ),
        AdvisoryReactionOption(
            id = "acyl_fc",
            title = "Friedel–Crafts Acylation Partner",
            productSummary = "Aryl Ketone (Ar–COR)",
            primaryReagent = "ArH, AlCl₃",
            conditions = "Dry DCM or CS₂, 0 °C → rt",
            mechanismTag = "Electrophilic Aromatic Substitution",
            regioOrStereoNote = "Forms acylium ion without carbocation rearrangement; requires activated or neutral arene.",
            compatibilityClass = ReagentCompatibilityClass.LEWIS_ACID_ALCL3,
            linkedReagentKeywords = listOf("alcl3", "friedel")
        )
    )

    private fun anhydrideRules(): List<AdvisoryReactionOption> = listOf(
        AdvisoryReactionOption(
            id = "anh_alcoholysis",
            title = "Alcoholysis → Ester (+ Carboxylic Acid)",
            productSummary = "Ester",
            primaryReagent = "R'OH, Pyridine / cat. DMAP",
            conditions = "Dry DCM, 0 °C → rt",
            mechanismTag = "Acyl Substitution",
            compatibilityClass = ReagentCompatibilityClass.ACYLATING_AC2O_PY,
            linkedReagentKeywords = listOf("ac2o", "dmap", "pyridine")
        ),
        AdvisoryReactionOption(
            id = "anh_aminolysis",
            title = "Aminolysis → Amide",
            productSummary = "Amide",
            primaryReagent = "R'NH₂, Et₃N",
            conditions = "Dry DCM or THF, 0 °C → rt",
            mechanismTag = "Acyl Substitution",
            compatibilityClass = ReagentCompatibilityClass.ACYLATING_AC2O_PY,
            linkedReagentKeywords = listOf("et3n", "amine")
        ),
        AdvisoryReactionOption(
            id = "anh_fc",
            title = "Friedel–Crafts Acylation Partner",
            productSummary = "Aryl Ketone / Keto-Acid",
            primaryReagent = "ArH, AlCl₃ (2 eq.)",
            conditions = "Dry DCM / nitrobenzene, 0 °C → rt",
            mechanismTag = "Electrophilic Aromatic Substitution",
            compatibilityClass = ReagentCompatibilityClass.LEWIS_ACID_ALCL3,
            linkedReagentKeywords = listOf("alcl3", "friedel")
        )
    )

    private fun primaryAlcoholRules(group: DetectedFunctionalGroup): List<AdvisoryReactionOption> {
        val isBenzylicOrAllylic = group.subClass?.let { it.contains("Benzylic") || it.contains("Allylic") } == true
        return listOf(
            AdvisoryReactionOption(
                id = "oh1_mild_ox",
                title = "Mild Oxidation → Aldehyde",
                productSummary = "Aldehyde",
                primaryReagent = "DMP (Dess–Martin) or Swern",
                conditions = "Dry DCM, 0 °C → rt (Swern: −78 °C)",
                alternativeReagents = buildList {
                    add("PCC / DCM")
                    if (isBenzylicOrAllylic) add("MnO₂ / DCM (selective for benzylic/allylic!)")
                },
                mechanismTag = "Selective Oxidation",
                regioOrStereoNote = if (isBenzylicOrAllylic) "Activated benzylic/allylic 1° alcohol oxidizes selectively with MnO₂ without touching simple aliphatic alcohols." else "Stops cleanly at the aldehyde without over-oxidation to the carboxylic acid.",
                compatibilityClass = ReagentCompatibilityClass.MILD_OXIDANT_DMP_SWERN,
                linkedReagentKeywords = listOf("dmp", "dess-martin", "swern", "pcc", "mno2")
            ),
            AdvisoryReactionOption(
                id = "oh1_strong_ox",
                title = "Strong Oxidation → Carboxylic Acid",
                productSummary = "Carboxylic Acid",
                primaryReagent = "Jones (CrO₃ / H₂SO₄) or TEMPO / NaClO",
                conditions = "Acetone / H₂O, 0 °C → rt",
                alternativeReagents = listOf("KMnO₄ / H₂O"),
                mechanismTag = "Exhaustive Oxidation",
                compatibilityClass = ReagentCompatibilityClass.STRONG_OXIDANT_JONES_KMNO4,
                linkedReagentKeywords = listOf("jones", "cro3", "tempo", "kmno4")
            ),
            AdvisoryReactionOption(
                id = "oh1_hal",
                title = "Halogenation → 1° Alkyl Halide",
                productSummary = "1° R–Cl / R–Br",
                primaryReagent = "SOCl₂ (Cl) or PBr₃ (Br)",
                conditions = "Dry DCM or Et₂O, 0 °C → rt",
                alternativeReagents = listOf("CBr₄ / PPh₃ (Appel reaction)"),
                mechanismTag = "Sₙ2 Substitution",
                compatibilityClass = ReagentCompatibilityClass.HALOGENATING_SOCL2_PBR3,
                linkedReagentKeywords = listOf("socl2", "pbr3", "appel")
            ),
            AdvisoryReactionOption(
                id = "oh1_sulfonate",
                title = "Sulfonylation → Tosylate / Mesylate",
                productSummary = "R–OTs / R–OMs (Leaving Group)",
                primaryReagent = "TsCl or MsCl, Et₃N",
                conditions = "Dry DCM, 0 °C → rt",
                mechanismTag = "Sulfonyl Transfer",
                regioOrStereoNote = "Converts poor –OH leaving group into an excellent Sₙ2/E2 leaving group with retention of configuration.",
                compatibilityClass = ReagentCompatibilityClass.ACYLATING_AC2O_PY,
                linkedReagentKeywords = listOf("tscl", "mscl", "tosyl", "mesyl")
            ),
            AdvisoryReactionOption(
                id = "oh1_silyl",
                title = "Silyl Protection → TBS Ether",
                productSummary = "R–OTBS (Protected Alcohol)",
                primaryReagent = "TBSCl, Imidazole",
                conditions = "Dry DMF or DCM, 0 °C → rt",
                alternativeReagents = listOf("TMSCl, Et₃N"),
                mechanismTag = "Alcohol Protection",
                regioOrStereoNote = "Stable to bases, hydrides, and Grignards; selectively removed with TBAF.",
                compatibilityClass = ReagentCompatibilityClass.ACYLATING_AC2O_PY,
                linkedReagentKeywords = listOf("tbscl", "tmscl", "tbaf", "imidazole")
            ),
            AdvisoryReactionOption(
                id = "oh1_williamson",
                title = "Williamson Ether Synthesis",
                productSummary = "Ether (R–O–R')",
                primaryReagent = "1) NaH  2) R'–Br / CH₃I",
                conditions = "Dry THF or DMF, 0 °C → rt",
                mechanismTag = "Deprotonation + Sₙ2",
                regioOrStereoNote = "Use methyl or 1° unhindered alkyl halide R'–X to avoid competing E2 elimination.",
                compatibilityClass = ReagentCompatibilityClass.STRONG_BASE_LDA,
                linkedReagentKeywords = listOf("nah", "williamson")
            ),
            AdvisoryReactionOption(
                id = "oh1_ester",
                title = "O-Acylation → Ester",
                productSummary = "Acetate / Ester",
                primaryReagent = "AcCl (or Ac₂O), Et₃N, cat. DMAP",
                conditions = "Dry DCM, 0 °C → rt",
                mechanismTag = "Acyl Substitution",
                compatibilityClass = ReagentCompatibilityClass.ACYLATING_AC2O_PY,
                linkedReagentKeywords = listOf("ac2o", "accl", "dmap")
            )
        )
    }

    private fun secondaryAlcoholRules(group: DetectedFunctionalGroup): List<AdvisoryReactionOption> {
        val isBenzylicOrAllylic = group.subClass?.let { it.contains("Benzylic") || it.contains("Allylic") } == true
        return listOf(
            AdvisoryReactionOption(
                id = "oh2_ox",
                title = "Oxidation → Ketone",
                productSummary = "Ketone",
                primaryReagent = "DMP (Dess–Martin) or Swern",
                conditions = "Dry DCM, 0 °C → rt",
                alternativeReagents = buildList {
                    add("PCC / DCM")
                    add("Jones (CrO₃ / H₂SO₄)")
                    if (isBenzylicOrAllylic) add("MnO₂ / DCM (selective!)")
                },
                mechanismTag = "Oxidation",
                compatibilityClass = ReagentCompatibilityClass.MILD_OXIDANT_DMP_SWERN,
                linkedReagentKeywords = listOf("dmp", "swern", "pcc", "jones", "mno2")
            ),
            AdvisoryReactionOption(
                id = "oh2_hal",
                title = "Halogenation → 2° Alkyl Halide (Inversion)",
                productSummary = "2° R–Cl / R–Br",
                primaryReagent = "SOCl₂ or PBr₃",
                conditions = "Dry DCM / Et₂O, 0 °C → rt",
                mechanismTag = "Sₙ2 Inversion",
                regioOrStereoNote = "Proceeds predominantly with Walden inversion of configuration at the stereocenter.",
                compatibilityClass = ReagentCompatibilityClass.HALOGENATING_SOCL2_PBR3,
                linkedReagentKeywords = listOf("socl2", "pbr3")
            ),
            AdvisoryReactionOption(
                id = "oh2_sulfonate",
                title = "Sulfonylation → Tosylate / Mesylate",
                productSummary = "2° R–OTs / R–OMs",
                primaryReagent = "TsCl or MsCl, Et₃N",
                conditions = "Dry DCM, 0 °C → rt",
                mechanismTag = "Sulfonyl Transfer",
                regioOrStereoNote = "Preserves stereochemistry; ideal setup for subsequent Sₙ2 inversion.",
                compatibilityClass = ReagentCompatibilityClass.ACYLATING_AC2O_PY,
                linkedReagentKeywords = listOf("tscl", "mscl")
            ),
            AdvisoryReactionOption(
                id = "oh2_dehyd",
                title = "Dehydration → Alkene",
                productSummary = "Zaitsev Alkene (C=C)",
                primaryReagent = "POCl₃ / Pyridine (or H₂SO₄, Δ)",
                conditions = "0 °C → rt (POCl₃) or reflux (H₂SO₄)",
                mechanismTag = "E2 / E1 Elimination",
                regioOrStereoNote = "POCl₃/py avoids carbocation rearrangements common with strong acid H₂SO₄.",
                compatibilityClass = ReagentCompatibilityClass.STRONG_ACID_H2SO4,
                linkedReagentKeywords = listOf("pocl3", "h2so4")
            ),
            AdvisoryReactionOption(
                id = "oh2_silyl",
                title = "Silyl Protection → TBS Ether",
                productSummary = "R–OTBS",
                primaryReagent = "TBSCl, Imidazole",
                conditions = "Dry DMF, rt",
                mechanismTag = "Alcohol Protection",
                compatibilityClass = ReagentCompatibilityClass.ACYLATING_AC2O_PY,
                linkedReagentKeywords = listOf("tbscl", "imidazole")
            )
        )
    }

    // 3° Alcohol: STRICTLY NO oxidation suggestions!
    private fun tertiaryAlcoholRules(): List<AdvisoryReactionOption> = listOf(
        AdvisoryReactionOption(
            id = "oh3_sn1_hal",
            title = "Sₙ1 Halogenation → 3° Alkyl Halide",
            productSummary = "3° R–Br / R–Cl",
            primaryReagent = "Conc. HBr or HCl",
            conditions = "0 °C → rt (rapid)",
            mechanismTag = "Sₙ1 Substitution",
            regioOrStereoNote = "Tertiary carbocation forms rapidly; proceed with racemization if chiral.",
            compatibilityClass = ReagentCompatibilityClass.STRONG_ACID_H2SO4,
            linkedReagentKeywords = listOf("hbr", "hcl")
        ),
        AdvisoryReactionOption(
            id = "oh3_dehyd",
            title = "Acid-Catalyzed Dehydration → Alkene",
            productSummary = "Most Substituted (Zaitsev) Alkene",
            primaryReagent = "H₂SO₄ (cat.) / Δ",
            conditions = "Reflux (or Burgess reagent, mild)",
            alternativeReagents = listOf("POCl₃ / Pyridine"),
            mechanismTag = "E1 Elimination",
            regioOrStereoNote = "Tertiary alcohols cannot be oxidized (no α-H), but eliminate cleanly to the most substituted alkene.",
            compatibilityClass = ReagentCompatibilityClass.STRONG_ACID_H2SO4,
            linkedReagentKeywords = listOf("h2so4", "pocl3")
        ),
        AdvisoryReactionOption(
            id = "oh3_hindered_silyl",
            title = "Hindered Silyl Protection → TMS / TES Ether",
            productSummary = "3° Silyl Ether",
            primaryReagent = "TMSOTf, 2,6-lutidine",
            conditions = "Dry DCM, 0 °C",
            mechanismTag = "Alcohol Protection",
            regioOrStereoNote = "Sterically hindered 3° –OH reacts sluggishly with standard AcCl or TBSCl; requires reactive triflate silylating agent.",
            compatibilityClass = ReagentCompatibilityClass.ACYLATING_AC2O_PY,
            intrinsicFeasibility = FeasibilityLevel.CONDITIONAL,
            intrinsicNote = "Steric bulk lowers acylation/protection rate.",
            linkedReagentKeywords = listOf("tms", "lutidine")
        )
    )

    // Phenol: STRICTLY NO DMP / PCC aliphatic oxidation!
    private fun phenolRules(): List<AdvisoryReactionOption> = listOf(
        AdvisoryReactionOption(
            id = "phenol_williamson",
            title = "Williamson Aryl Ether Synthesis",
            productSummary = "Aryl Ether (Ar–OR)",
            primaryReagent = "K₂CO₃, R–Br / CH₃I",
            conditions = "Acetone or DMF, 50–60 °C",
            mechanismTag = "Deprotonation + Sₙ2",
            regioOrStereoNote = "Phenol (pKa ≈ 10) deprotonates cleanly with mild K₂CO₃ (unlike aliphatic alcohols, which need NaH).",
            compatibilityClass = ReagentCompatibilityClass.MILD_BASE_K2CO3,
            linkedReagentKeywords = listOf("k2co3", "williamson")
        ),
        AdvisoryReactionOption(
            id = "phenol_acylation",
            title = "O-Acylation → Phenyl Ester",
            productSummary = "Phenyl Acetate (Ar–OAc)",
            primaryReagent = "Ac₂O / Et₃N (cat. DMAP)",
            conditions = "Dry DCM, 0 °C → rt",
            mechanismTag = "Acyl Substitution",
            regioOrStereoNote = "Tones down strong ortho/para ring activation (e.g., before nitration or Friedel–Crafts).",
            compatibilityClass = ReagentCompatibilityClass.ACYLATING_AC2O_PY,
            linkedReagentKeywords = listOf("ac2o", "dmap", "et3n")
        ),
        AdvisoryReactionOption(
            id = "phenol_triflate",
            title = "Triflation → Aryl Triflate (Cross-Coupling Handle)",
            productSummary = "Aryl Triflate (Ar–OTf)",
            primaryReagent = "Tf₂O, Pyridine",
            conditions = "Dry DCM, 0 °C → rt",
            mechanismTag = "Sulfonyl Transfer",
            regioOrStereoNote = "Converts phenolic –OH into a premier Pd cross-coupling partner (Suzuki, Heck, Sonogashira, Buchwald–Hartwig).",
            compatibilityClass = ReagentCompatibilityClass.ACYLATING_AC2O_PY,
            linkedReagentKeywords = listOf("tf2o", "triflate", "pyridine")
        )
    )

    private fun epoxideRules(): List<AdvisoryReactionOption> = listOf(
        AdvisoryReactionOption(
            id = "epox_basic_open",
            title = "Basic / Nucleophilic Ring Opening (Sₙ2)",
            productSummary = "β-Substituted Alcohol",
            primaryReagent = "RMgBr, NaOR, or NaCN",
            conditions = "Dry THF / Et₂O (then H₃O⁺)",
            mechanismTag = "Sₙ2 Ring Opening",
            regioOrStereoNote = "Regioselective anti-attack at the LESS-substituted carbon.",
            compatibilityClass = ReagentCompatibilityClass.ORGANOMETALLIC_GRIGNARD,
            linkedReagentKeywords = listOf("rmgbr", "naor", "nacn", "epoxide")
        ),
        AdvisoryReactionOption(
            id = "epox_acid_open",
            title = "Acid-Catalyzed Ring Opening",
            productSummary = "β-Alkoxy / Bromo Alcohol",
            primaryReagent = "H⁺ / R'OH or HBr",
            conditions = "0 °C → rt",
            mechanismTag = "Acidic Ring Opening",
            regioOrStereoNote = "Protonated epoxide directs anti-attack to the MORE-substituted carbon (carbocation-like transition state).",
            compatibilityClass = ReagentCompatibilityClass.STRONG_ACID_H2SO4,
            linkedReagentKeywords = listOf("hbr", "h2so4", "epoxide")
        ),
        AdvisoryReactionOption(
            id = "epox_lah",
            title = "Hydride Reduction → More-Substituted Alcohol",
            productSummary = "Alcohol",
            primaryReagent = "1) LiAlH₄  2) H₃O⁺",
            conditions = "Dry THF or Et₂O, 0 °C → rt",
            mechanismTag = "Sₙ2 Hydride Opening",
            regioOrStereoNote = "Hydride attacks the less-hindered carbon, placing the –OH on the MORE-substituted carbon.",
            compatibilityClass = ReagentCompatibilityClass.STRONG_HYDRIDE_LAH,
            linkedReagentKeywords = listOf("lialh4")
        )
    )

    private fun acetalRules(group: DetectedFunctionalGroup): List<AdvisoryReactionOption> = listOf(
        AdvisoryReactionOption(
            id = "acetal_deprotect",
            title = "Acid Hydrolysis Deprotection",
            productSummary = if (group.type == FunctionalGroupType.KETAL || group.type == FunctionalGroupType.HEMIKETAL) "Ketone" else "Aldehyde",
            primaryReagent = "H₃O⁺ (aq. HCl / TsOH)",
            conditions = "THF / H₂O or acetone / H₂O, rt → 50 °C",
            mechanismTag = "Acetal Hydrolysis",
            regioOrStereoNote = "Acid-labile protecting group — completely STABLE to bases, hydrides (NaBH₄, LiAlH₄), Grignards, and most oxidants.",
            compatibilityClass = ReagentCompatibilityClass.STRONG_ACID_H2SO4,
            linkedReagentKeywords = listOf("hcl", "tsoh", "acetal")
        )
    )

    private fun arylEtherRules(): List<AdvisoryReactionOption> = listOf(
        AdvisoryReactionOption(
            id = "aryl_ether_bbr3",
            title = "Demethylation → Phenol",
            productSummary = "Phenol (Ar–OH)",
            primaryReagent = "BBr₃",
            conditions = "Dry DCM, −78 °C → rt",
            alternativeReagents = listOf("Conc. HBr / AcOH, reflux", "EtSNa / DMF, Δ"),
            mechanismTag = "Lewis-Acid Cleavage",
            regioOrStereoNote = "Mild, high-yielding cleavage of aryl methyl ethers via Sₙ2 attack on the methyl carbon.",
            compatibilityClass = ReagentCompatibilityClass.LEWIS_ACID_ALCL3,
            linkedReagentKeywords = listOf("bbr3", "hbr")
        )
    )

    private fun dialkylEtherRules(): List<AdvisoryReactionOption> = listOf(
        AdvisoryReactionOption(
            id = "ether_hbr",
            title = "Harsh Acid Cleavage → Alcohol + Alkyl Halide",
            productSummary = "Alkyl Halide + Alcohol",
            primaryReagent = "Conc. HBr or HI",
            conditions = "Reflux (100–120 °C)",
            mechanismTag = "Acidic Cleavage (Sₙ2/Sₙ1)",
            regioOrStereoNote = "Dialkyl ethers are generally inert and serve as ideal reaction solvents; cleavage requires forcing HBr/HI.",
            compatibilityClass = ReagentCompatibilityClass.STRONG_ACID_H2SO4,
            intrinsicFeasibility = FeasibilityLevel.CONDITIONAL,
            intrinsicNote = "Generally inert under standard synthetic conditions.",
            linkedReagentKeywords = listOf("hbr", "hi")
        )
    )

    private fun vinylEtherRules(): List<AdvisoryReactionOption> = listOf(
        AdvisoryReactionOption(
            id = "vinyl_ether_hyd",
            title = "Acid Hydrolysis → Carbonyl",
            productSummary = "Aldehyde or Ketone",
            primaryReagent = "aq. HCl / THF",
            conditions = "rt",
            mechanismTag = "Enol Ether Hydrolysis",
            compatibilityClass = ReagentCompatibilityClass.STRONG_ACID_H2SO4,
            linkedReagentKeywords = listOf("hcl")
        )
    )

    private fun silylEtherRules(): List<AdvisoryReactionOption> = listOf(
        AdvisoryReactionOption(
            id = "silyl_tbaf",
            title = "Deprotection → Free Alcohol",
            productSummary = "Alcohol (R–OH)",
            primaryReagent = "TBAF",
            conditions = "Dry THF, 0 °C → rt",
            alternativeReagents = listOf("HF·py", "AcOH / H₂O"),
            mechanismTag = "Fluoride Desilylation",
            regioOrStereoNote = "Orthogonal to base, hydride, and Grignard conditions; strong Si–F bond drives rapid cleavage.",
            compatibilityClass = ReagentCompatibilityClass.STRONG_NUCLEOPHILE_SN2,
            linkedReagentKeywords = listOf("tbaf", "hf")
        )
    )

    private fun carbamateRules(): List<AdvisoryReactionOption> = listOf(
        AdvisoryReactionOption(
            id = "carbamate_deprot",
            title = "Carbamate Deprotection → Free Amine",
            productSummary = "Amine (R₂NH)",
            primaryReagent = "TFA / DCM (for Boc) or H₂ / Pd-C (for Cbz)",
            conditions = "0 °C → rt",
            mechanismTag = "Protecting Group Cleavage",
            regioOrStereoNote = "Protects amines cleanly against acylations and oxidations; choose TFA (Boc) or hydrogenolysis (Cbz).",
            compatibilityClass = ReagentCompatibilityClass.STRONG_ACID_H2SO4,
            linkedReagentKeywords = listOf("tfa", "boc", "cbz", "pd-c")
        )
    )

    private fun carbonateRules(): List<AdvisoryReactionOption> = listOf(
        AdvisoryReactionOption(
            id = "carbonate_hyd",
            title = "Base Hydrolysis → Alcohol(s)",
            productSummary = "Alcohol / Diol (+ CO₂)",
            primaryReagent = "NaOH or K₂CO₃ / MeOH–H₂O",
            conditions = "rt → 60 °C",
            mechanismTag = "Base Hydrolysis",
            compatibilityClass = ReagentCompatibilityClass.MILD_BASE_K2CO3,
            linkedReagentKeywords = listOf("k2co3", "naoh")
        )
    )

    private fun ureaRules(): List<AdvisoryReactionOption> = listOf(
        AdvisoryReactionOption(
            id = "urea_inert",
            title = "Highly Stable (Forcing Hydrolysis Only)",
            productSummary = "Amines (+ CO₂)",
            primaryReagent = "Conc. HCl or NaOH, Δ",
            conditions = "High heat, prolonged",
            mechanismTag = "Hydrolysis",
            compatibilityClass = ReagentCompatibilityClass.STRONG_ACID_H2SO4,
            intrinsicFeasibility = FeasibilityLevel.CONDITIONAL,
            intrinsicNote = "Resonance-stabilized ureas are strongly resistant to mild bases, acids, and NaBH₄.",
            linkedReagentKeywords = listOf("hcl", "naoh")
        )
    )

    private fun thioesterRules(): List<AdvisoryReactionOption> = listOf(
        AdvisoryReactionOption(
            id = "thioester_fukuyama",
            title = "Fukuyama Coupling → Ketone",
            productSummary = "Ketone",
            primaryReagent = "RZnI, cat. Pd(PPh₃)₄",
            conditions = "Dry THF / toluene, rt",
            mechanismTag = "Pd-Catalyzed Cross-Coupling",
            compatibilityClass = ReagentCompatibilityClass.PD_CROSS_COUPLING,
            linkedReagentKeywords = listOf("pd", "fukuyama")
        )
    )

    private fun peroxideRules(): List<AdvisoryReactionOption> = listOf(
        AdvisoryReactionOption(
            id = "peroxide_red",
            title = "Mild Reduction → Alcohol(s)",
            productSummary = "Alcohol(s)",
            primaryReagent = "PPh₃ or Me₂S",
            conditions = "DCM, 0 °C → rt",
            mechanismTag = "O–O Cleavage",
            regioOrStereoNote = "Safely quenches labile, potentially explosive O–O bonds.",
            compatibilityClass = ReagentCompatibilityClass.NEUTRAL_CONDENSATION,
            linkedReagentKeywords = listOf("pph3", "me2s")
        )
    )

    private fun enolRules(): List<AdvisoryReactionOption> = listOf(
        AdvisoryReactionOption(
            id = "enol_tautomer",
            title = "Keto–Enol Tautomerization",
            productSummary = "Ketone / Aldehyde",
            primaryReagent = "Trace H⁺ or OH⁻",
            conditions = "Rapid equilibrium at rt",
            mechanismTag = "Tautomerization",
            compatibilityClass = ReagentCompatibilityClass.NEUTRAL_CONDENSATION,
            linkedReagentKeywords = emptyList()
        )
    )
}
