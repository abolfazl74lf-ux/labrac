package com.example.ui.calculators.synthesisexplorer

/**
 * Nitrogen, Sulfur, and Boron advisory rules supporting [PiAromaticHalideRules].
 */
object NitrogenSulfurRules {

    fun rulesForGroup(group: DetectedFunctionalGroup): List<AdvisoryReactionOption> = when (group.type) {
        FunctionalGroupType.ANILINE -> anilineRules()
        FunctionalGroupType.PRIMARY_AMINE, FunctionalGroupType.SECONDARY_AMINE -> amineRules(group)
        FunctionalGroupType.TERTIARY_AMINE -> tertiaryAmineRules()
        FunctionalGroupType.PRIMARY_AMIDE -> amideRules(isPrimary = true)
        FunctionalGroupType.SECONDARY_AMIDE, FunctionalGroupType.TERTIARY_AMIDE, FunctionalGroupType.LACTAM -> amideRules(isPrimary = false)
        FunctionalGroupType.IMIDE -> imideRules()
        FunctionalGroupType.NITRILE -> nitrileRules()
        FunctionalGroupType.NITRO -> nitroRules()
        FunctionalGroupType.IMINE, FunctionalGroupType.OXIME, FunctionalGroupType.HYDRAZONE -> imineLikeRules(group)
        FunctionalGroupType.AZIDE -> azideRules()
        FunctionalGroupType.DIAZONIUM -> diazoniumRules()
        FunctionalGroupType.SULFONAMIDE -> sulfonamideRules()
        FunctionalGroupType.SULFONIC_ACID -> sulfonicAcidRules()
        FunctionalGroupType.SULFONATE_ESTER -> sulfonateEsterRules()
        FunctionalGroupType.THIOL -> thiolRules()
        FunctionalGroupType.THIOETHER -> thioetherRules()
        FunctionalGroupType.SULFOXIDE -> sulfoxideRules()
        FunctionalGroupType.SULFONE -> sulfoneRules()
        FunctionalGroupType.DISULFIDE -> disulfideRules()
        FunctionalGroupType.BORONIC_ACID, FunctionalGroupType.BORONATE_ESTER -> boronicRules()
        else -> emptyList()
    }

    private fun amineRules(group: DetectedFunctionalGroup): List<AdvisoryReactionOption> = listOf(
        AdvisoryReactionOption(
            id = "amine_amide_coupling",
            title = "Amide Coupling → Amide",
            productSummary = "Amide (R–CONHR')",
            primaryReagent = "RCOOH, EDC·HCl / HOBt (or AcCl / Et₃N)",
            conditions = "Dry DCM or DMF, 0 °C → rt",
            mechanismTag = "Acyl Substitution",
            compatibilityClass = ReagentCompatibilityClass.COUPLING_DCC_EDC,
            linkedReagentKeywords = listOf("edc", "dcc", "hobt", "accl")
        ),
        AdvisoryReactionOption(
            id = "amine_reductive_amin",
            title = "Reductive Amination → Alkylated Amine",
            productSummary = if (group.type == FunctionalGroupType.PRIMARY_AMINE) "2° Amine" else "3° Amine",
            primaryReagent = "R'CHO / R'₂CO, NaBH₃CN, cat. AcOH",
            conditions = "MeOH or DCE, rt (pH 5–6)",
            mechanismTag = "Imine Formation + Reduction",
            regioOrStereoNote = "Cleanly avoids over-alkylation to quaternary ammonium salts.",
            compatibilityClass = ReagentCompatibilityClass.NEUTRAL_CONDENSATION,
            linkedReagentKeywords = listOf("nabh3cn", "nabh(oac)3")
        ),
        AdvisoryReactionOption(
            id = "amine_boc",
            title = "Boc Protection → Carbamate",
            productSummary = "N-Boc Amine",
            primaryReagent = "Boc₂O, Et₃N",
            conditions = "DCM or THF/H₂O, 0 °C → rt",
            mechanismTag = "Amine Protection",
            regioOrStereoNote = "Stable to bases, hydrides, and Grignards; cleaved cleanly with TFA / DCM.",
            compatibilityClass = ReagentCompatibilityClass.ACYLATING_AC2O_PY,
            linkedReagentKeywords = listOf("boc2o", "boc", "et3n")
        ),
        AdvisoryReactionOption(
            id = "amine_sulfonylation",
            title = "Sulfonylation → Sulfonamide",
            productSummary = "Sulfonamide (R–NHSO₂Ar)",
            primaryReagent = "TsCl or MsCl, Pyridine / Et₃N",
            conditions = "Dry DCM, 0 °C → rt",
            mechanismTag = "Sulfonyl Transfer",
            compatibilityClass = ReagentCompatibilityClass.ACYLATING_AC2O_PY,
            linkedReagentKeywords = listOf("tscl", "mscl", "pyridine")
        )
    )

    private fun anilineRules(): List<AdvisoryReactionOption> = listOf(
        AdvisoryReactionOption(
            id = "aniline_diazotization",
            title = "Diazotization → Aryl Diazonium (Sandmeyer Gateway)",
            productSummary = "Ar–N₂⁺ (→ Ar–Cl/Br/I/CN/OH/F)",
            primaryReagent = "NaNO₂, aq. HCl",
            conditions = "0–5 °C (ice bath)",
            alternativeReagents = listOf("CuBr / CuCl / CuCN (Sandmeyer)", "KI (Ar–I)", "H₃PO₂ (Ar–H)"),
            mechanismTag = "Diazotization / Sandmeyer",
            regioOrStereoNote = "Keep strictly ≤ 5 °C to prevent premature hydrolysis to phenol.",
            compatibilityClass = ReagentCompatibilityClass.STRONG_ACID_H2SO4,
            linkedReagentKeywords = listOf("nano2", "sandmeyer", "diazonium")
        ),
        AdvisoryReactionOption(
            id = "aniline_acylation",
            title = "N-Acylation → Acetanilide (Tones Down Ring)",
            productSummary = "Aryl Amide (Ar–NHAc)",
            primaryReagent = "Ac₂O, Et₃N (or AcCl / py)",
            conditions = "Dry DCM, 0 °C → rt",
            mechanismTag = "Acyl Substitution",
            regioOrStereoNote = "Protects aniline nitrogen from AlCl₃ adduct formation and moderates strong o/p activation.",
            compatibilityClass = ReagentCompatibilityClass.ACYLATING_AC2O_PY,
            linkedReagentKeywords = listOf("ac2o", "accl", "et3n")
        ),
        AdvisoryReactionOption(
            id = "aniline_boc",
            title = "Boc Protection → Aryl Carbamate",
            productSummary = "Ar–NHBoc",
            primaryReagent = "Boc₂O, THF / Δ",
            conditions = "THF, 50 °C (or cat. DMAP)",
            mechanismTag = "Amine Protection",
            compatibilityClass = ReagentCompatibilityClass.ACYLATING_AC2O_PY,
            linkedReagentKeywords = listOf("boc2o", "boc")
        ),
        AdvisoryReactionOption(
            id = "aniline_coupling",
            title = "Amide Coupling → Aryl Amide",
            productSummary = "Anilide (Ar–NHCOR)",
            primaryReagent = "RCOOH, EDC·HCl / HOBt",
            conditions = "Dry DCM or DMF, rt",
            mechanismTag = "Carbodiimide Coupling",
            compatibilityClass = ReagentCompatibilityClass.COUPLING_DCC_EDC,
            linkedReagentKeywords = listOf("edc", "dcc", "hobt")
        )
    )

    private fun tertiaryAmineRules(): List<AdvisoryReactionOption> = listOf(
        AdvisoryReactionOption(
            id = "amine3_noxide",
            title = "N-Oxidation → Amine N-Oxide (Cope Elimination Prep)",
            productSummary = "R₃N⁺–O⁻",
            primaryReagent = "mCPBA or H₂O₂",
            conditions = "DCM, 0 °C → rt",
            mechanismTag = "Oxidation",
            compatibilityClass = ReagentCompatibilityClass.ELECTROPHILIC_PERACID_MCPBA,
            linkedReagentKeywords = listOf("mcpba", "h2o2")
        ),
        AdvisoryReactionOption(
            id = "amine3_quat",
            title = "Quaternization → Ammonium Salt",
            productSummary = "R₄N⁺ X⁻",
            primaryReagent = "CH₃I or R'–Br",
            conditions = "MeCN or Et₂O, rt",
            mechanismTag = "Sₙ2 Alkylation",
            compatibilityClass = ReagentCompatibilityClass.STRONG_NUCLEOPHILE_SN2,
            linkedReagentKeywords = listOf("ch3i")
        )
    )

    private fun amideRules(isPrimary: Boolean): List<AdvisoryReactionOption> = buildList {
        add(
            AdvisoryReactionOption(
                id = "amide_lah",
                title = "Reduction → Amine",
                productSummary = "Amine (R–CH₂–NR'₂)",
                primaryReagent = "1) LiAlH₄  2) H₂O workup",
                conditions = "Dry THF, reflux",
                mechanismTag = "Strong Hydride Reduction",
                regioOrStereoNote = "Amides are inert to NaBH₄; strong LiAlH₄ reduces C=O completely to –CH₂–.",
                compatibilityClass = ReagentCompatibilityClass.STRONG_HYDRIDE_LAH,
                linkedReagentKeywords = listOf("lialh4")
            )
        )
        add(
            AdvisoryReactionOption(
                id = "amide_hydrolysis",
                title = "Vigorous Hydrolysis → Carboxylic Acid + Amine",
                productSummary = "R–COOH + R'₂NH",
                primaryReagent = "6 M HCl, Δ (or NaOH, Δ)",
                conditions = "Reflux (harsh, prolonged)",
                mechanismTag = "Amide Hydrolysis",
                compatibilityClass = ReagentCompatibilityClass.STRONG_ACID_H2SO4,
                linkedReagentKeywords = listOf("hcl", "naoh")
            )
        )
        if (isPrimary) {
            add(
                AdvisoryReactionOption(
                    id = "amide1_dehyd_nitrile",
                    title = "Dehydration → Nitrile",
                    productSummary = "Nitrile (R–C≡N)",
                    primaryReagent = "POCl₃ (or TFAA / Et₃N)",
                    conditions = "Dry DCM, 0 °C → rt (or reflux)",
                    mechanismTag = "Dehydration",
                    regioOrStereoNote = "Clean conversion of 1° amides to nitriles under mild TFAA/Et₃N conditions.",
                    compatibilityClass = ReagentCompatibilityClass.HALOGENATING_SOCL2_PBR3,
                    linkedReagentKeywords = listOf("pocl3", "tfaa", "socl2")
                )
            )
        }
    }

    private fun imideRules(): List<AdvisoryReactionOption> = listOf(
        AdvisoryReactionOption(
            id = "imide_gabriel",
            title = "Gabriel Cleavage / Hydrazinolysis → 1° Amine",
            productSummary = "1° Amine",
            primaryReagent = "NH₂NH₂·H₂O (or aq. NaOH / Δ)",
            conditions = "EtOH, reflux",
            mechanismTag = "Acyl Substitution",
            compatibilityClass = ReagentCompatibilityClass.MILD_BASE_K2CO3,
            linkedReagentKeywords = listOf("hydrazine", "gabriel")
        )
    )

    private fun nitrileRules(): List<AdvisoryReactionOption> = listOf(
        AdvisoryReactionOption(
            id = "nitrile_hydrolysis",
            title = "Hydrolysis → Carboxylic Acid",
            productSummary = "Carboxylic Acid",
            primaryReagent = "H₃O⁺ (6 M HCl) or NaOH, Δ",
            conditions = "Reflux (100 °C)",
            mechanismTag = "Hydrolysis",
            compatibilityClass = ReagentCompatibilityClass.STRONG_ACID_H2SO4,
            linkedReagentKeywords = listOf("hcl", "h2so4", "naoh")
        ),
        AdvisoryReactionOption(
            id = "nitrile_full_red",
            title = "Full Reduction → 1° Amine",
            productSummary = "1° Amine (R–CH₂NH₂)",
            primaryReagent = "1) LiAlH₄  2) H₂O (or H₂ / Raney Ni)",
            conditions = "Dry THF, 0 °C → reflux",
            mechanismTag = "Hydride / Catalytic Reduction",
            compatibilityClass = ReagentCompatibilityClass.STRONG_HYDRIDE_LAH,
            linkedReagentKeywords = listOf("lialh4", "raney", "pd-c")
        ),
        AdvisoryReactionOption(
            id = "nitrile_dibal",
            title = "Partial Reduction → Aldehyde",
            productSummary = "Aldehyde (R–CHO)",
            primaryReagent = "1) DIBAL-H (1 eq.)  2) H₃O⁺",
            conditions = "Dry toluene / DCM, −78 °C",
            mechanismTag = "Controlled Reduction",
            regioOrStereoNote = "Stops at the imine aluminum salt, which hydrolyzes cleanly to the aldehyde.",
            compatibilityClass = ReagentCompatibilityClass.PARTIAL_HYDRIDE_DIBAL,
            linkedReagentKeywords = listOf("dibal")
        ),
        AdvisoryReactionOption(
            id = "nitrile_grignard",
            title = "Grignard Addition → Ketone",
            productSummary = "Ketone (R–CO–R')",
            primaryReagent = "1) R'MgBr  2) H₃O⁺",
            conditions = "Dry Et₂O / THF, reflux",
            mechanismTag = "Nucleophilic Addition + Hydrolysis",
            regioOrStereoNote = "Imine salt resists a second addition, yielding a clean ketone after workup.",
            compatibilityClass = ReagentCompatibilityClass.ORGANOMETALLIC_GRIGNARD,
            linkedReagentKeywords = listOf("rmgbr", "grignard")
        )
    )

    private fun nitroRules(): List<AdvisoryReactionOption> = listOf(
        AdvisoryReactionOption(
            id = "nitro_fe_hcl",
            title = "Chemoselective Reduction → Aniline / Amine",
            productSummary = "1° Amine / Aniline (Ar–NH₂)",
            primaryReagent = "Fe / HCl (or SnCl₂·2H₂O / EtOH)",
            conditions = "EtOH / H₂O, 60–80 °C",
            mechanismTag = "Transfer Reduction",
            regioOrStereoNote = "Reduces –NO₂ cleanly while sparing aryl halides, alkenes, esters, and nitriles!",
            compatibilityClass = ReagentCompatibilityClass.NEUTRAL_CONDENSATION,
            linkedReagentKeywords = listOf("sncl2", "fe", "hcl", "nitro")
        ),
        AdvisoryReactionOption(
            id = "nitro_h2_pdc",
            title = "Catalytic Hydrogenation → Aniline / Amine",
            productSummary = "1° Amine / Aniline (Ar–NH₂)",
            primaryReagent = "H₂ (1–3 atm), Pd/C",
            conditions = "MeOH or EtOAc, rt",
            mechanismTag = "Catalytic Hydrogenation",
            regioOrStereoNote = "Clean workup (filter Pd/C); watch out for competing reduction of alkenes, alkynes, or aryl bromides.",
            compatibilityClass = ReagentCompatibilityClass.CATALYTIC_HYDROGENATION_PD_C,
            linkedReagentKeywords = listOf("pd-c", "h2", "hydrogenation")
        )
    )

    private fun imineLikeRules(group: DetectedFunctionalGroup): List<AdvisoryReactionOption> = listOf(
        AdvisoryReactionOption(
            id = "imine_red",
            title = "Reduction → Amine",
            productSummary = "Amine",
            primaryReagent = "NaBH₃CN or NaBH₄",
            conditions = "MeOH, 0 °C → rt",
            mechanismTag = "Hydride Reduction",
            compatibilityClass = ReagentCompatibilityClass.MILD_HYDRIDE_NABH4,
            linkedReagentKeywords = listOf("nabh3cn", "nabh4")
        ),
        AdvisoryReactionOption(
            id = "imine_hyd",
            title = "Acid Hydrolysis → Carbonyl",
            productSummary = "Aldehyde / Ketone",
            primaryReagent = "aq. H₃O⁺",
            conditions = "THF / H₂O, rt",
            mechanismTag = "Hydrolysis",
            compatibilityClass = ReagentCompatibilityClass.STRONG_ACID_H2SO4,
            linkedReagentKeywords = listOf("hcl")
        )
    )

    private fun azideRules(): List<AdvisoryReactionOption> = listOf(
        AdvisoryReactionOption(
            id = "azide_click",
            title = "CuAAC Click Cycloaddition → 1,2,3-Triazole",
            productSummary = "1,4-Disubstituted 1,2,3-Triazole",
            primaryReagent = "Terminal Alkyne, CuSO₄ / Na-ascorbate",
            conditions = "t-BuOH / H₂O, rt",
            mechanismTag = "Bioorthogonal [3+2] Cycloaddition",
            compatibilityClass = ReagentCompatibilityClass.NEUTRAL_CONDENSATION,
            linkedReagentKeywords = listOf("click", "cuso4")
        ),
        AdvisoryReactionOption(
            id = "azide_staudinger",
            title = "Staudinger Reduction → 1° Amine",
            productSummary = "1° Amine",
            primaryReagent = "PPh₃, H₂O",
            conditions = "THF, rt",
            alternativeReagents = listOf("H₂ / Pd-C"),
            mechanismTag = "Staudinger Reduction",
            regioOrStereoNote = "Ultra-mild and chemoselective; leaves esters, amides, alkenes, and halides intact.",
            compatibilityClass = ReagentCompatibilityClass.NEUTRAL_CONDENSATION,
            linkedReagentKeywords = listOf("pph3", "staudinger")
        )
    )

    private fun diazoniumRules(): List<AdvisoryReactionOption> = listOf(
        AdvisoryReactionOption(
            id = "diaz_sandmeyer",
            title = "Sandmeyer Substitution → Ar–X / Ar–CN",
            productSummary = "Aryl Halide or Nitrile",
            primaryReagent = "CuBr / CuCl / CuCN (or KI)",
            conditions = "0 °C → 60 °C",
            mechanismTag = "Radical Nucleophilic Aromatic Substitution",
            compatibilityClass = ReagentCompatibilityClass.NEUTRAL_CONDENSATION,
            linkedReagentKeywords = listOf("sandmeyer", "cubr", "cucn", "ki")
        )
    )

    private fun sulfonamideRules(): List<AdvisoryReactionOption> = listOf(
        AdvisoryReactionOption(
            id = "sulfonamide_deprot",
            title = "Sulfonamide Cleavage (Forcing) → Amine",
            productSummary = "Amine",
            primaryReagent = "HBr / Phenol or SmI₂",
            conditions = "Reflux (or mild for Ns group: PhSH / K₂CO₃)",
            mechanismTag = "Protecting Group Cleavage",
            compatibilityClass = ReagentCompatibilityClass.STRONG_ACID_H2SO4,
            intrinsicFeasibility = FeasibilityLevel.CONDITIONAL,
            intrinsicNote = "Tosylmethyl/tosyl amides are very robust against acids, bases, and hydrides.",
            linkedReagentKeywords = listOf("hbr", "phsh")
        )
    )

    private fun sulfonicAcidRules(): List<AdvisoryReactionOption> = listOf(
        AdvisoryReactionOption(
            id = "so3h_chloride",
            title = "Activation → Sulfonyl Chloride",
            productSummary = "R–SO₂Cl",
            primaryReagent = "SOCl₂ or PCl₅",
            conditions = "Reflux",
            mechanismTag = "Sulfonyl Activation",
            compatibilityClass = ReagentCompatibilityClass.HALOGENATING_SOCL2_PBR3,
            linkedReagentKeywords = listOf("socl2", "pcl5")
        ),
        AdvisoryReactionOption(
            id = "so3h_desulfonation",
            title = "Protodesulfonation (Aromatic Blocking Group Removal)",
            productSummary = "Ar–H",
            primaryReagent = "Dil. H₂SO₄ / H₂O (steam)",
            conditions = "100–140 °C",
            mechanismTag = "Reverse EAS",
            compatibilityClass = ReagentCompatibilityClass.STRONG_ACID_H2SO4,
            linkedReagentKeywords = listOf("h2so4")
        )
    )

    private fun sulfonateEsterRules(): List<AdvisoryReactionOption> = listOf(
        AdvisoryReactionOption(
            id = "ots_sn2",
            title = "Sₙ2 Displacement (Superb Leaving Group)",
            productSummary = "Substituted Product (Inversion)",
            primaryReagent = "NaCN, NaN₃, R'SNa, or NaOR'",
            conditions = "DMF or DMSO, rt → 60 °C",
            mechanismTag = "Sₙ2 Substitution",
            regioOrStereoNote = "–OTs / –OMs react 10³–10⁴× faster than halides with clean Walden inversion.",
            compatibilityClass = ReagentCompatibilityClass.STRONG_NUCLEOPHILE_SN2,
            linkedReagentKeywords = listOf("nacn", "nan3", "dmf", "dmso")
        )
    )

    private fun thiolRules(): List<AdvisoryReactionOption> = listOf(
        AdvisoryReactionOption(
            id = "thiol_alkylation",
            title = "S-Alkylation → Thioether",
            productSummary = "Sulfide (R–S–R')",
            primaryReagent = "R'–Br, K₂CO₃ (or Et₃N)",
            conditions = "DMF or acetone, rt",
            mechanismTag = "Sₙ2 Alkylation",
            compatibilityClass = ReagentCompatibilityClass.MILD_BASE_K2CO3,
            linkedReagentKeywords = listOf("k2co3", "et3n")
        ),
        AdvisoryReactionOption(
            id = "thiol_disulfide",
            title = "Mild Oxidation → Disulfide",
            productSummary = "Disulfide (R–S–S–R)",
            primaryReagent = "I₂ / Et₃N (or H₂O₂)",
            conditions = "MeOH / DCM, rt",
            mechanismTag = "Oxidative Coupling",
            compatibilityClass = ReagentCompatibilityClass.NEUTRAL_CONDENSATION,
            linkedReagentKeywords = listOf("i2", "h2o2")
        )
    )

    private fun thioetherRules(): List<AdvisoryReactionOption> = listOf(
        AdvisoryReactionOption(
            id = "thioether_sulfoxide",
            title = "Controlled Oxidation → Sulfoxide",
            productSummary = "Sulfoxide (R–S(=O)–R')",
            primaryReagent = "mCPBA (1.0 eq.) or NaIO₄",
            conditions = "DCM, −20 °C → 0 °C",
            mechanismTag = "Oxidation",
            compatibilityClass = ReagentCompatibilityClass.ELECTROPHILIC_PERACID_MCPBA,
            linkedReagentKeywords = listOf("mcpba", "naio4")
        ),
        AdvisoryReactionOption(
            id = "thioether_sulfone",
            title = "Full Oxidation → Sulfone",
            productSummary = "Sulfone (R–SO₂–R')",
            primaryReagent = "mCPBA (2.2 eq.) or Oxone",
            conditions = "DCM, 0 °C → rt",
            mechanismTag = "Exhaustive Oxidation",
            compatibilityClass = ReagentCompatibilityClass.ELECTROPHILIC_PERACID_MCPBA,
            linkedReagentKeywords = listOf("mcpba", "oxone")
        )
    )

    private fun sulfoxideRules(): List<AdvisoryReactionOption> = listOf(
        AdvisoryReactionOption(
            id = "sulfoxide_sulfone",
            title = "Oxidation → Sulfone",
            productSummary = "Sulfone (R–SO₂–R')",
            primaryReagent = "mCPBA (1.1 eq.)",
            conditions = "DCM, 0 °C → rt",
            mechanismTag = "Oxidation",
            compatibilityClass = ReagentCompatibilityClass.ELECTROPHILIC_PERACID_MCPBA,
            linkedReagentKeywords = listOf("mcpba")
        )
    )

    private fun sulfoneRules(): List<AdvisoryReactionOption> = listOf(
        AdvisoryReactionOption(
            id = "sulfone_alpha_dep",
            title = "α-Deprotonation & Alkylation (Julia-Type Chemistry)",
            productSummary = "α-Substituted Sulfone",
            primaryReagent = "1) n-BuLi or LDA  2) R'–X",
            conditions = "Dry THF, −78 °C",
            mechanismTag = "Deprotonation + Sₙ2",
            regioOrStereoNote = "Sulfones strongly stabilize α-carbanions and are highly resistant to reduction/hydrolysis.",
            compatibilityClass = ReagentCompatibilityClass.STRONG_BASE_LDA,
            linkedReagentKeywords = listOf("lda", "buli")
        )
    )

    private fun disulfideRules(): List<AdvisoryReactionOption> = listOf(
        AdvisoryReactionOption(
            id = "disulfide_red",
            title = "Reduction → Two Thiols",
            productSummary = "2 R–SH",
            primaryReagent = "DTT, TCEP, or Zn / AcOH",
            conditions = "THF / H₂O, rt",
            mechanismTag = "Reductive Cleavage",
            compatibilityClass = ReagentCompatibilityClass.NEUTRAL_CONDENSATION,
            linkedReagentKeywords = listOf("dtt", "tcep")
        )
    )

    private fun boronicRules(): List<AdvisoryReactionOption> = listOf(
        AdvisoryReactionOption(
            id = "boronic_suzuki",
            title = "Suzuki–Miyaura Cross-Coupling",
            productSummary = "Biaryl / Coupled C(sp²)–C(sp²)",
            primaryReagent = "Ar'–Br/I/OTf, Pd(PPh₃)₄, K₂CO₃",
            conditions = "THF / H₂O or dioxane, 80 °C",
            mechanismTag = "Pd-Catalyzed Cross-Coupling",
            regioOrStereoNote = "Retains alkene stereochemistry completely; tolerates water, –OH, esters, and amides.",
            compatibilityClass = ReagentCompatibilityClass.PD_CROSS_COUPLING,
            linkedReagentKeywords = listOf("suzuki", "pd(pph3)4", "k2co3")
        ),
        AdvisoryReactionOption(
            id = "boronic_oxidation",
            title = "Oxidation → Phenol / Alcohol",
            productSummary = "Ar–OH / R–OH",
            primaryReagent = "H₂O₂ / NaOH",
            conditions = "THF / H₂O, 0 °C → rt",
            mechanismTag = "Oxidative Deboronation",
            compatibilityClass = ReagentCompatibilityClass.NUCLEOPHILIC_EPOXIDATION_H2O2_OH,
            linkedReagentKeywords = listOf("h2o2", "naoh")
        )
    )
}
