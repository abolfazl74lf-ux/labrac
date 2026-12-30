package com.example.ui.calculators.synthesisexplorer

/**
 * Part 2 of LabRAC's Textbook-Accurate Reactivity Rulebook:
 * Alkenes, Conjugated Dienes, Alkynes, Halides (with strict β-H & steric gating!),
 * Aromatic & Heterocyclic Ring EAS/SₙAr, C–H sites, and delegates N/S/B to [NitrogenSulfurRules].
 */
object PiAromaticHalideRules {

    private val STRONG_SNAR_EWGS = setOf(
        FunctionalGroupType.NITRO,
        FunctionalGroupType.NITRILE,
        FunctionalGroupType.ALDEHYDE,
        FunctionalGroupType.KETONE,
        FunctionalGroupType.SULFONE
    )

    fun rulesForGroup(
        group: DetectedFunctionalGroup,
        electronicReport: ElectronicAnalysisReport
    ): List<AdvisoryReactionOption> = when (group.type) {
        FunctionalGroupType.ALKENE -> alkeneRules(group, electronicReport)
        FunctionalGroupType.TERMINAL_ALKYNE -> alkyneRules(isTerminal = true)
        FunctionalGroupType.INTERNAL_ALKYNE, FunctionalGroupType.ALKYNE -> alkyneRules(isTerminal = false)
        FunctionalGroupType.ALKYL_HALIDE -> alkylHalideRules(group, electronicReport)
        FunctionalGroupType.ARYL_HALIDE -> arylOrVinylHalideRules(group, electronicReport, isAryl = true)
        FunctionalGroupType.VINYL_HALIDE -> arylOrVinylHalideRules(group, electronicReport, isAryl = false)
        else -> NitrogenSulfurRules.rulesForGroup(group)
    }

    // --- 1. Alkenes & Conjugated Dienes ---
    private fun alkeneRules(
        group: DetectedFunctionalGroup,
        report: ElectronicAnalysisReport
    ): List<AdvisoryReactionOption> {
        val bondIds = group.bondIds
        val michaelMatch = report.michaelAcceptors.firstOrNull { it.alkeneBondId in bondIds }
        val isDiene = report.conjugatedDienes.any { it.bond1Id in bondIds || it.bond2Id in bondIds }

        return buildList {
            if (michaelMatch != null) {
                add(
                    AdvisoryReactionOption(
                        id = "alkene_michael_gilman",
                        title = "1,4-Conjugate Addition (Gilman Cuprate)",
                        productSummary = "β-Substituted ${michaelMatch.ewgLabel}",
                        primaryReagent = "1) R₂CuLi  2) H₃O⁺",
                        conditions = "Dry Et₂O / THF, −78 °C → 0 °C",
                        mechanismTag = "1,4-Conjugate Addition",
                        regioOrStereoNote = "Electron-deficient conjugated alkene accepts soft nucleophiles cleanly at the β-carbon.",
                        compatibilityClass = ReagentCompatibilityClass.GILMAN_CUPRATE,
                        linkedReagentKeywords = listOf("r2culi", "gilman", "cuprate")
                    )
                )
                add(
                    AdvisoryReactionOption(
                        id = "alkene_michael_donor",
                        title = "Michael Addition (Soft Enolate Donor)",
                        productSummary = "1,5-Dicarbonyl Adduct",
                        primaryReagent = "Diethyl Malonate / NaOEt",
                        conditions = "EtOH, rt → 50 °C",
                        mechanismTag = "Michael Addition",
                        compatibilityClass = ReagentCompatibilityClass.MILD_BASE_K2CO3,
                        linkedReagentKeywords = listOf("naoet", "malonate", "michael")
                    )
                )
                add(
                    AdvisoryReactionOption(
                        id = "alkene_nuc_epox",
                        title = "Nucleophilic Epoxidation → α,β-Epoxy ${michaelMatch.ewgLabel}",
                        productSummary = "Epoxy Carbonyl",
                        primaryReagent = "H₂O₂ / NaOH",
                        conditions = "MeOH / H₂O, 0 °C → rt",
                        mechanismTag = "Weitz–Scheffer Epoxidation",
                        regioOrStereoNote = "Preferred over mCPBA for electron-deficient conjugated alkenes.",
                        compatibilityClass = ReagentCompatibilityClass.NUCLEOPHILIC_EPOXIDATION_H2O2_OH,
                        linkedReagentKeywords = listOf("h2o2", "naoh")
                    )
                )
                add(
                    AdvisoryReactionOption(
                        id = "alkene_h2_pdc_conj",
                        title = "Catalytic Hydrogenation (C=C over C=O)",
                        productSummary = "Saturated ${michaelMatch.ewgLabel}",
                        primaryReagent = "H₂ (1 atm), Pd/C",
                        conditions = "EtOAc or MeOH, rt",
                        mechanismTag = "syn-Hydrogenation",
                        regioOrStereoNote = "H₂/Pd-C selectively reduces the C=C double bond while leaving ketones/esters/acids intact!",
                        compatibilityClass = ReagentCompatibilityClass.CATALYTIC_HYDROGENATION_PD_C,
                        linkedReagentKeywords = listOf("pd-c", "h2")
                    )
                )
                add(
                    AdvisoryReactionOption(
                        id = "alkene_mcpba_slow",
                        title = "Electrophilic Epoxidation (mCPBA — Slow)",
                        productSummary = "Epoxide",
                        primaryReagent = "mCPBA",
                        conditions = "DCM, rt → Δ (sluggish)",
                        mechanismTag = "Electrophilic Epoxidation",
                        compatibilityClass = ReagentCompatibilityClass.ELECTROPHILIC_PERACID_MCPBA,
                        intrinsicFeasibility = FeasibilityLevel.CONDITIONAL,
                        intrinsicNote = "Slow on electron-deficient enones/enoates; nucleophilic H₂O₂/NaOH is preferred.",
                        linkedReagentKeywords = listOf("mcpba")
                    )
                )
                return@buildList
            }

            if (isDiene) {
                add(
                    AdvisoryReactionOption(
                        id = "diene_diels_alder",
                        title = "Diels–Alder [4+2] Cycloaddition",
                        productSummary = "Cyclohexene Adduct",
                        primaryReagent = "Maleic Anhydride (or Dienophile)",
                        conditions = "Toluene, 80–110 °C",
                        mechanismTag = "Pericyclic [4+2] Cycloaddition",
                        regioOrStereoNote = "Concerted syn-addition from the s-cis conformation; favors the endo product under kinetic control.",
                        compatibilityClass = ReagentCompatibilityClass.NEUTRAL_CONDENSATION,
                        linkedReagentKeywords = listOf("diels", "maleic")
                    )
                )
            }

            add(
                AdvisoryReactionOption(
                    id = "alkene_h2_pdc",
                    title = "Catalytic Hydrogenation → Alkane",
                    productSummary = "Alkane (syn-addition)",
                    primaryReagent = "H₂, Pd/C (or PtO₂)",
                    conditions = "EtOAc or MeOH, 1 atm, rt",
                    mechanismTag = "syn-Hydrogenation",
                    compatibilityClass = ReagentCompatibilityClass.CATALYTIC_HYDROGENATION_PD_C,
                    linkedReagentKeywords = listOf("pd-c", "h2")
                )
            )
            add(
                AdvisoryReactionOption(
                    id = "alkene_mcpba",
                    title = "Epoxidation → Epoxide (syn)",
                    productSummary = "Epoxide (Oxirane)",
                    primaryReagent = "mCPBA",
                    conditions = "DCM, 0 °C → rt",
                    mechanismTag = "Prilezhaev Epoxidation",
                    regioOrStereoNote = "Concerted syn-addition; preserves cis/trans alkene stereochemistry completely.",
                    compatibilityClass = ReagentCompatibilityClass.ELECTROPHILIC_PERACID_MCPBA,
                    linkedReagentKeywords = listOf("mcpba")
                )
            )
            add(
                AdvisoryReactionOption(
                    id = "alkene_oso4",
                    title = "Dihydroxylation → syn-1,2-Diol",
                    productSummary = "syn-1,2-Diol",
                    primaryReagent = "OsO₄ (cat.), NMO",
                    conditions = "Acetone / H₂O, rt",
                    alternativeReagents = listOf("Cold dil. KMnO₄ / OH⁻"),
                    mechanismTag = "syn-Dihydroxylation",
                    compatibilityClass = ReagentCompatibilityClass.NEUTRAL_CONDENSATION,
                    linkedReagentKeywords = listOf("oso4", "nmo")
                )
            )
            add(
                AdvisoryReactionOption(
                    id = "alkene_hydroboration",
                    title = "Hydroboration–Oxidation → Anti-Markovnikov Alcohol",
                    productSummary = "Alcohol (Anti-Markovnikov, syn)",
                    primaryReagent = "1) BH₃·THF  2) H₂O₂, NaOH",
                    conditions = "THF, 0 °C → rt",
                    alternativeReagents = listOf("9-BBN (higher steric regioselectivity)"),
                    mechanismTag = "Anti-Markovnikov syn-Hydration",
                    regioOrStereoNote = "–OH installs at the LESS-substituted carbon via concerted syn-addition without rearrangement.",
                    compatibilityClass = ReagentCompatibilityClass.MILD_HYDRIDE_NABH4,
                    linkedReagentKeywords = listOf("bh3", "9-bbn", "h2o2")
                )
            )
            add(
                AdvisoryReactionOption(
                    id = "alkene_oxymerc",
                    title = "Oxymercuration–Demercuration → Markovnikov Alcohol",
                    productSummary = "Alcohol (Markovnikov)",
                    primaryReagent = "1) Hg(OAc)₂, H₂O  2) NaBH₄",
                    conditions = "THF / H₂O, rt",
                    mechanismTag = "Markovnikov Hydration",
                    regioOrStereoNote = "–OH installs at the MORE-substituted carbon without carbocation rearrangement.",
                    compatibilityClass = ReagentCompatibilityClass.MILD_HYDRIDE_NABH4,
                    linkedReagentKeywords = listOf("hg(oac)2", "oxymerc", "nabh4")
                )
            )
            add(
                AdvisoryReactionOption(
                    id = "alkene_br2",
                    title = "Bromination → anti-Vicinal Dibromide",
                    productSummary = "trans / anti-1,2-Dibromide",
                    primaryReagent = "Br₂",
                    conditions = "DCM, 0 °C",
                    mechanismTag = "anti-Halogenation",
                    regioOrStereoNote = "Proceeds through a cyclic bromonium ion giving strict anti-stereochemistry.",
                    compatibilityClass = ReagentCompatibilityClass.ELECTROPHILIC_HALOGEN_BR2,
                    linkedReagentKeywords = listOf("br2")
                )
            )
            add(
                AdvisoryReactionOption(
                    id = "alkene_ozonolysis",
                    title = "Ozonolysis (Reductive) → Aldehydes / Ketones",
                    productSummary = "Cleaved Carbonyls (C=O + O=C)",
                    primaryReagent = "1) O₃  2) Me₂S (or PPh₃)",
                    conditions = "DCM / MeOH, −78 °C",
                    mechanismTag = "Oxidative Cleavage",
                    regioOrStereoNote = "Cleanly cleaves C=C into two C=O fragments; Me₂S prevents over-oxidation of aldehydes.",
                    compatibilityClass = ReagentCompatibilityClass.OZONOLYSIS,
                    linkedReagentKeywords = listOf("o3", "ozone", "me2s")
                )
            )
        }
    }

    // --- 2. Alkynes ---
    private fun alkyneRules(isTerminal: Boolean): List<AdvisoryReactionOption> = buildList {
        add(
            AdvisoryReactionOption(
                id = "alkyne_lindlar",
                title = "Partial Reduction → cis-Alkene",
                productSummary = "(Z / cis)-Alkene",
                primaryReagent = "H₂, Lindlar Catalyst",
                conditions = "EtOAc / quinoline, 1 atm, rt",
                mechanismTag = "syn-Partial Hydrogenation",
                regioOrStereoNote = "Poisoned Pd/CaCO₃ catalyst stops cleanly at the cis-alkene.",
                compatibilityClass = ReagentCompatibilityClass.LINDLAR_PARTIAL_H2,
                linkedReagentKeywords = listOf("lindlar", "h2")
            )
        )
        if (!isTerminal) {
            add(
                AdvisoryReactionOption(
                    id = "alkyne_birch_trans",
                    title = "Dissolving Metal Reduction → trans-Alkene",
                    productSummary = "(E / trans)-Alkene",
                    primaryReagent = "Na / NH₃(l)",
                    conditions = "−33 °C to −78 °C",
                    mechanismTag = "anti-Partial Reduction",
                    regioOrStereoNote = "Single-electron reduction gives clean trans-stereochemistry (avoid on terminal alkynes — deprotonates instead).",
                    compatibilityClass = ReagentCompatibilityClass.DISSOLVING_METAL_NA_NH3,
                    linkedReagentKeywords = listOf("na", "nh3", "birch")
                )
            )
        }
        add(
            AdvisoryReactionOption(
                id = "alkyne_h2_pdc",
                title = "Full Hydrogenation → Alkane",
                productSummary = "Alkane",
                primaryReagent = "H₂ (excess), Pd/C",
                conditions = "EtOAc or MeOH, rt",
                mechanismTag = "Complete Hydrogenation",
                compatibilityClass = ReagentCompatibilityClass.CATALYTIC_HYDROGENATION_PD_C,
                linkedReagentKeywords = listOf("pd-c", "h2")
            )
        )
        add(
            AdvisoryReactionOption(
                id = "alkyne_hydration_markov",
                title = "Hydration → Ketone (Markovnikov)",
                productSummary = if (isTerminal) "Methyl Ketone" else "Ketone",
                primaryReagent = "H₂O, H₂SO₄, cat. HgSO₄",
                conditions = "THF / H₂O, 50 °C",
                mechanismTag = "Hydration + Tautomerization",
                compatibilityClass = ReagentCompatibilityClass.STRONG_ACID_H2SO4,
                linkedReagentKeywords = listOf("hgso4", "h2so4")
            )
        )
        if (isTerminal) {
            add(
                AdvisoryReactionOption(
                    id = "alkyne_hydroboration",
                    title = "Hydroboration–Oxidation → Aldehyde",
                    productSummary = "Aldehyde (Anti-Markovnikov)",
                    primaryReagent = "1) (c-Hex)₂BH or 9-BBN  2) H₂O₂, NaOH",
                    conditions = "THF, 0 °C → rt",
                    mechanismTag = "Anti-Markovnikov Hydration",
                    regioOrStereoNote = "Bulky dialkylborane prevents double addition and yields the terminal aldehyde cleanly.",
                    compatibilityClass = ReagentCompatibilityClass.MILD_HYDRIDE_NABH4,
                    linkedReagentKeywords = listOf("9-bbn", "bh3", "h2o2")
                )
            )
            add(
                AdvisoryReactionOption(
                    id = "alkyne_alkylation",
                    title = "Deprotonation & Alkylation → Internal Alkyne",
                    productSummary = "Internal Alkyne (R–C≡C–R')",
                    primaryReagent = "1) n-BuLi (or NaNH₂)  2) 1° R'–Br",
                    conditions = "Dry THF, −78 °C → rt",
                    mechanismTag = "Deprotonation + Sₙ2 (C–C)",
                    regioOrStereoNote = "Terminal alkyne proton (pKa ≈ 25) is cleanly deprotonated; use methyl or 1° unhindered R'–X.",
                    compatibilityClass = ReagentCompatibilityClass.STRONG_BASE_LDA,
                    linkedReagentKeywords = listOf("buli", "nanh2", "lda")
                )
            )
            add(
                AdvisoryReactionOption(
                    id = "alkyne_sonogashira",
                    title = "Sonogashira Cross-Coupling → Aryl Alkyne",
                    productSummary = "Internal Aryl Alkyne (Ar–C≡C–R)",
                    primaryReagent = "Ar–I/Br, Pd(PPh₃)₂Cl₂, CuI, Et₃N",
                    conditions = "THF / DMF, rt → 60 °C",
                    mechanismTag = "Pd/Cu Cross-Coupling",
                    compatibilityClass = ReagentCompatibilityClass.PD_CROSS_COUPLING,
                    linkedReagentKeywords = listOf("sonogashira", "pd", "cui")
                )
            )
            add(
                AdvisoryReactionOption(
                    id = "alkyne_click",
                    title = "CuAAC Click Reaction → 1,2,3-Triazole",
                    productSummary = "1,4-Disubstituted 1,2,3-Triazole",
                    primaryReagent = "R'–N₃, CuSO₄ / Na-ascorbate",
                    conditions = "t-BuOH / H₂O, rt",
                    mechanismTag = "[3+2] Cycloaddition",
                    compatibilityClass = ReagentCompatibilityClass.NEUTRAL_CONDENSATION,
                    linkedReagentKeywords = listOf("click", "cuso4", "azide")
                )
            )
        }
    }

    // --- 3. Alkyl Halides (STRICT β-H & Steric Gating!) ---
    private fun alkylHalideRules(
        group: DetectedFunctionalGroup,
        report: ElectronicAnalysisReport
    ): List<AdvisoryReactionOption> {
        val perceived = report.functionalGroupReport.perceivedMolecule
        val cAlpha = group.coreAtomIds.mapNotNull { perceived.atomById(it) }.firstOrNull { it.element == "C" }
        val steric = cAlpha?.let { report.stericByAtomId[it.atomId] } ?: StericHindrance.UNHINDERED
        val sub = group.subClass.orEmpty()

        val isTertiary = sub.contains("3°")
        val isSecondary = sub.contains("2°")
        val isMethyl = sub.contains("Methyl")
        val isNeopentyl = !isTertiary && steric == StericHindrance.HINDERING_TERTIARY_OR_NEOPENTYL

        // Count eligible β-hydrogens on adjacent non-aromatic carbon atoms
        val betaHydrogenCount = if (cAlpha == null) 0 else {
            cAlpha.neighborAtomIds
                .mapNotNull { perceived.atomById(it) }
                .filter { it.element == "C" && !it.isAromatic }
                .sumOf { it.implicitHydrogens + it.explicitHCount }
        }

        return buildList {
            when {
                isTertiary -> {
                    add(
                        AdvisoryReactionOption(
                            id = "hal3_sn2_blocked",
                            title = "Sₙ2 Substitution (Blocked)",
                            productSummary = "No Sₙ2 Product",
                            primaryReagent = "Strong Nucleophiles (NaCN, NaN₃, R'O⁻)",
                            conditions = "Polar aprotic solvent",
                            mechanismTag = "Sₙ2 (Sterically Blocked)",
                            compatibilityClass = ReagentCompatibilityClass.STRONG_NUCLEOPHILE_SN2,
                            intrinsicFeasibility = FeasibilityLevel.UNFAVORABLE_BLOCKED,
                            intrinsicNote = "3° carbon is too sterically hindered for Sₙ2 backside attack.",
                            linkedReagentKeywords = listOf("nacn", "nan3")
                        )
                    )
                    if (betaHydrogenCount >= 1) {
                        add(
                            AdvisoryReactionOption(
                                id = "hal3_e2",
                                title = "E2 Elimination → Alkene",
                                productSummary = "Alkene (Hofmann w/ t-BuOK, Zaitsev w/ NaOEt)",
                                primaryReagent = "t-BuOK or NaOEt",
                                conditions = "t-BuOH / EtOH, rt → 60 °C",
                                mechanismTag = "E2 Elimination",
                                regioOrStereoNote = "$betaHydrogenCount β-H available; bulky t-BuOK favors less-substituted Hofmann alkene.",
                                compatibilityClass = ReagentCompatibilityClass.BULKY_BASE_TBUOK,
                                linkedReagentKeywords = listOf("t-buok", "naoet", "e2")
                            )
                        )
                    }
                    add(
                        AdvisoryReactionOption(
                            id = "hal3_sn1",
                            title = "Sₙ1 Solvolysis → 3° Alcohol / Ether",
                            productSummary = "3° Alcohol or Ether",
                            primaryReagent = "H₂O / EtOH (polar protic)",
                            conditions = "Warm (40–60 °C)",
                            mechanismTag = "Sₙ1 Substitution",
                            regioOrStereoNote = "Stable 3° carbocation forms readily; expect racemization at chiral centers.",
                            compatibilityClass = ReagentCompatibilityClass.NEUTRAL_CONDENSATION,
                            linkedReagentKeywords = listOf("sn1")
                        )
                    )
                }

                isNeopentyl -> {
                    add(
                        AdvisoryReactionOption(
                            id = "hal_neo_sn2_blocked",
                            title = "Sₙ2 Substitution (Blocked — Neopentyl Hindrance)",
                            productSummary = "Negligible Sₙ2 Reaction",
                            primaryReagent = "NaCN, NaN₃, R'ONa, etc.",
                            conditions = "DMF / DMSO",
                            mechanismTag = "Sₙ2 (β-Sterically Blocked)",
                            compatibilityClass = ReagentCompatibilityClass.STRONG_NUCLEOPHILE_SN2,
                            intrinsicFeasibility = FeasibilityLevel.UNFAVORABLE_BLOCKED,
                            intrinsicNote = "Neopentyl β-branching sterically blocks Sₙ2 backside attack despite 1° degree.",
                            linkedReagentKeywords = listOf("nacn", "nan3")
                        )
                    )
                    if (betaHydrogenCount >= 1) {
                        add(
                            AdvisoryReactionOption(
                                id = "hal_neo_e2",
                                title = "E2 Elimination → Alkene",
                                productSummary = "Alkene",
                                primaryReagent = "t-BuOK",
                                conditions = "t-BuOH / Δ",
                                mechanismTag = "E2 Elimination",
                                compatibilityClass = ReagentCompatibilityClass.BULKY_BASE_TBUOK,
                                linkedReagentKeywords = listOf("t-buok")
                            )
                        )
                    }
                }

                isSecondary -> {
                    add(
                        AdvisoryReactionOption(
                            id = "hal2_sn2",
                            title = "Sₙ2 Substitution (Non-Basic Nucleophile)",
                            productSummary = "R–CN / R–N₃ / R–SR' / R–I (Inversion)",
                            primaryReagent = "NaN₃, NaCN, R'SNa, or NaI",
                            conditions = "DMSO or DMF, rt → 60 °C",
                            mechanismTag = "Sₙ2 (Walden Inversion)",
                            regioOrStereoNote = "Use weak-base/strong-nucleophile ions in polar aprotic solvent to minimize competing E2.",
                            compatibilityClass = ReagentCompatibilityClass.STRONG_NUCLEOPHILE_SN2,
                            linkedReagentKeywords = listOf("nan3", "nacn", "dmso", "dmf")
                        )
                    )
                    if (betaHydrogenCount >= 1) {
                        add(
                            AdvisoryReactionOption(
                                id = "hal2_e2",
                                title = "E2 Elimination → Alkene",
                                productSummary = "Alkene (t-BuOK: Hofmann / NaOEt: Zaitsev)",
                                primaryReagent = "t-BuOK or NaOEt",
                                conditions = "THF / EtOH, rt → 60 °C",
                                mechanismTag = "E2 Elimination",
                                regioOrStereoNote = "Anti-periplanar elimination ($betaHydrogenCount β-H available).",
                                compatibilityClass = ReagentCompatibilityClass.BULKY_BASE_TBUOK,
                                linkedReagentKeywords = listOf("t-buok", "naoet")
                            )
                        )
                    }
                }

                else -> {
                    // Methyl, unhindered 1°, Benzylic, or Allylic
                    add(
                        AdvisoryReactionOption(
                            id = "hal1_sn2_cn",
                            title = "Sₙ2 Cyanation → Nitrile (+1 Carbon)",
                            productSummary = "Nitrile (R–CN)",
                            primaryReagent = "NaCN or KCN",
                            conditions = "DMSO or DMF, rt → 60 °C",
                            mechanismTag = "Sₙ2 Substitution",
                            regioOrStereoNote = "Clean, high-yielding chain extension.",
                            compatibilityClass = ReagentCompatibilityClass.STRONG_NUCLEOPHILE_SN2,
                            linkedReagentKeywords = listOf("nacn", "kcn", "dmso")
                        )
                    )
                    add(
                        AdvisoryReactionOption(
                            id = "hal1_sn2_n3",
                            title = "Sₙ2 Azidation → Azide (Click / Amine Precursor)",
                            productSummary = "Azide (R–N₃)",
                            primaryReagent = "NaN₃",
                            conditions = "DMF or DMSO, rt → 50 °C",
                            alternativeReagents = listOf("Gabriel Synthesis (K-phthalimide → 1° Amine)"),
                            mechanismTag = "Sₙ2 Substitution",
                            compatibilityClass = ReagentCompatibilityClass.STRONG_NUCLEOPHILE_SN2,
                            linkedReagentKeywords = listOf("nan3", "gabriel", "phthalimide")
                        )
                    )
                    add(
                        AdvisoryReactionOption(
                            id = "hal1_sn2_ether",
                            title = "Williamson Ether / Thioether Synthesis",
                            productSummary = "Ether (R–OR') or Thioether (R–SR')",
                            primaryReagent = "R'ONa (or R'SNa)",
                            conditions = "THF / EtOH, rt → reflux",
                            alternativeReagents = listOf("aq. NaOH (Hydrolysis → 1° Alcohol)"),
                            mechanismTag = "Sₙ2 Substitution",
                            compatibilityClass = ReagentCompatibilityClass.STRONG_NUCLEOPHILE_SN2,
                            linkedReagentKeywords = listOf("naor", "naoh", "williamson")
                        )
                    )
                    // STRICT β-H CHECK: Methyl (0 β-H) & Benzyl (0 sp3 β-H) NEVER offer E2!
                    if (betaHydrogenCount >= 1 && !isMethyl) {
                        add(
                            AdvisoryReactionOption(
                                id = "hal1_e2",
                                title = "E2 Elimination → Terminal Alkene",
                                productSummary = "Terminal Alkene",
                                primaryReagent = "t-BuOK",
                                conditions = "t-BuOH / THF, 50 °C",
                                mechanismTag = "E2 Elimination",
                                regioOrStereoNote = "Bulky base suppresses Sₙ2 ($betaHydrogenCount β-H available).",
                                compatibilityClass = ReagentCompatibilityClass.BULKY_BASE_TBUOK,
                                linkedReagentKeywords = listOf("t-buok")
                            )
                        )
                    }
                }
            }

            add(
                AdvisoryReactionOption(
                    id = "hal_grignard",
                    title = "Grignard Reagent Formation",
                    productSummary = "Organomagnesium Reagent (R–MgX)",
                    primaryReagent = "Mg turnings (cat. I₂)",
                    conditions = "Dry THF or Et₂O, 0 °C → reflux",
                    mechanismTag = "Oxidative Insertion",
                    regioOrStereoNote = "Requires strictly anhydrous solvent and no acidic protons (–OH, –NH, –COOH) or electrophilic carbonyls.",
                    compatibilityClass = ReagentCompatibilityClass.ORGANOMETALLIC_GRIGNARD,
                    linkedReagentKeywords = listOf("mg", "grignard")
                )
            )
        }
    }

    // --- 4. Aryl & Vinyl Halides ---
    private fun arylOrVinylHalideRules(
        group: DetectedFunctionalGroup,
        report: ElectronicAnalysisReport,
        isAryl: Boolean
    ): List<AdvisoryReactionOption> {
        val halElement = group.subClass?.substringAfter("–")?.take(2)?.trim() ?: "Br"
        val isFOrCl = halElement == "F" || halElement == "Cl"
        val hasOpEwg = isAryl && report.functionalGroupReport.groups.any { it.type in STRONG_SNAR_EWGS }

        return buildList {
            add(
                AdvisoryReactionOption(
                    id = "sp2_hal_sn2_blocked",
                    title = "Sₙ2 / Sₙ1 Substitution (Not Possible at sp² C–X)",
                    productSummary = "No Reaction",
                    primaryReagent = "Standard Nucleophiles (NaCN, R'O⁻, etc.)",
                    conditions = "N/A",
                    mechanismTag = "Blocked at sp² Carbon",
                    compatibilityClass = ReagentCompatibilityClass.STRONG_NUCLEOPHILE_SN2,
                    intrinsicFeasibility = FeasibilityLevel.UNFAVORABLE_BLOCKED,
                    intrinsicNote = "Sₙ2 backside attack and Sₙ1 ionization do NOT occur on aryl/vinyl halides.",
                    linkedReagentKeywords = emptyList()
                )
            )
            add(
                AdvisoryReactionOption(
                    id = "sp2_hal_suzuki",
                    title = "Suzuki–Miyaura Cross-Coupling",
                    productSummary = "Biaryl / Coupled Alkene",
                    primaryReagent = "R–B(OH)₂, Pd(PPh₃)₄, K₂CO₃",
                    conditions = "THF / H₂O or dioxane, 80 °C",
                    mechanismTag = "Pd-Catalyzed Cross-Coupling",
                    compatibilityClass = ReagentCompatibilityClass.PD_CROSS_COUPLING,
                    linkedReagentKeywords = listOf("suzuki", "pd(pph3)4", "boronic")
                )
            )
            add(
                AdvisoryReactionOption(
                    id = "sp2_hal_heck",
                    title = "Heck Cross-Coupling",
                    productSummary = "Substituted (E)-Alkene",
                    primaryReagent = "Alkene, Pd(OAc)₂, PPh₃, Et₃N",
                    conditions = "DMF or MeCN, 80–100 °C",
                    mechanismTag = "Pd-Catalyzed Cross-Coupling",
                    compatibilityClass = ReagentCompatibilityClass.PD_CROSS_COUPLING,
                    linkedReagentKeywords = listOf("heck", "pd(oac)2")
                )
            )
            add(
                AdvisoryReactionOption(
                    id = "sp2_hal_sonogashira",
                    title = "Sonogashira Cross-Coupling",
                    productSummary = "Aryl / Enyne Alkyne",
                    primaryReagent = "Terminal Alkyne, Pd(PPh₃)₂Cl₂, CuI, Et₃N",
                    conditions = "THF / DMF, rt → 60 °C",
                    mechanismTag = "Pd/Cu Cross-Coupling",
                    compatibilityClass = ReagentCompatibilityClass.PD_CROSS_COUPLING,
                    linkedReagentKeywords = listOf("sonogashira", "cui", "pd")
                )
            )
            add(
                AdvisoryReactionOption(
                    id = "sp2_hal_buchwald",
                    title = "Buchwald–Hartwig Amination",
                    productSummary = "Aryl / Vinyl Amine",
                    primaryReagent = "R₂NH, Pd₂(dba)₃, Ligand, NaO-tBu",
                    conditions = "Toluene, 90–110 °C",
                    mechanismTag = "Pd-Catalyzed C–N Coupling",
                    compatibilityClass = ReagentCompatibilityClass.PD_CROSS_COUPLING,
                    linkedReagentKeywords = listOf("buchwald", "pd")
                )
            )
            add(
                AdvisoryReactionOption(
                    id = "sp2_hal_li_mg",
                    title = "Grignard / Lithium–Halogen Exchange",
                    productSummary = "Ar–MgBr / Ar–Li",
                    primaryReagent = "Mg (THF, Δ) or n-BuLi (−78 °C)",
                    conditions = "Dry THF or Et₂O",
                    mechanismTag = "Metalation",
                    compatibilityClass = ReagentCompatibilityClass.ORGANOMETALLIC_GRIGNARD,
                    intrinsicFeasibility = if (isFOrCl) FeasibilityLevel.CONDITIONAL else FeasibilityLevel.FAVORED,
                    intrinsicNote = if (isFOrCl) "Best for Br/I; aryl chlorides/fluorides are sluggish." else null,
                    linkedReagentKeywords = listOf("buli", "mg", "grignard")
                )
            )
            if (hasOpEwg) {
                add(
                    AdvisoryReactionOption(
                        id = "aryl_hal_snar",
                        title = "SₙAr Nucleophilic Aromatic Substitution",
                        productSummary = "Ar–Nu (Meisenheimer Intermediate)",
                        primaryReagent = "NaOMe, R₂NH, or NaN₃",
                        conditions = "DMF / MeOH, rt → 80 °C",
                        mechanismTag = "SₙAr Addition–Elimination",
                        regioOrStereoNote = "Activated by ortho/para strong EWG (–NO₂, –CN, –CHO, –COR, –SO₂R).",
                        compatibilityClass = ReagentCompatibilityClass.STRONG_NUCLEOPHILE_SN2,
                        linkedReagentKeywords = listOf("snar", "naome")
                    )
                )
            }
        }
    }

    // --- 5. Aromatic Ring & Heterocycle EAS / SₙAr ---
    fun rulesForEasPosition(easPos: EasPositionAnalysis): List<AdvisoryReactionOption> {
        when (easPos.ringSystemType) {
            RingSystemType.PYRIDINE_RING -> return listOf(
                AdvisoryReactionOption(
                    id = "pyr_snar",
                    title = if (easPos.isSnArSite) "SₙAr / Chichibabin Amination (Favored at C2/C4)" else "SₙAr (Not Favored at C3)",
                    productSummary = "2- or 4-Aminopyridine / Substituted Pyridine",
                    primaryReagent = "NaNH₂ (Chichibabin) or Nu⁻ (on halo-pyridine)",
                    conditions = "Liquid NH₃ or toluene, 100 °C",
                    mechanismTag = "SₙAr / Chichibabin",
                    compatibilityClass = ReagentCompatibilityClass.STRONG_BASE_LDA,
                    intrinsicFeasibility = if (easPos.isSnArSite) FeasibilityLevel.FAVORED else FeasibilityLevel.UNFAVORABLE_BLOCKED,
                    intrinsicNote = easPos.reactionNote,
                    linkedReagentKeywords = listOf("nanh2", "chichibabin")
                ),
                AdvisoryReactionOption(
                    id = "pyr_eas",
                    title = "Harsh EAS (Nitration / Bromination at C3)",
                    productSummary = "3-Substituted Pyridine",
                    primaryReagent = "KNO₃ / H₂SO₄ (300 °C) or Br₂ / oleum",
                    conditions = "Very forcing conditions",
                    mechanismTag = "Electrophilic Aromatic Substitution",
                    compatibilityClass = ReagentCompatibilityClass.STRONG_ACID_H2SO4,
                    intrinsicFeasibility = if (easPos.isSnArSite) FeasibilityLevel.UNFAVORABLE_BLOCKED else FeasibilityLevel.CONDITIONAL,
                    intrinsicNote = "Electron-deficient pyridine resists EAS; C3 is least deactivated.",
                    linkedReagentKeywords = listOf("h2so4", "br2")
                ),
                AdvisoryReactionOption(
                    id = "pyr_noxide",
                    title = "N-Oxidation → Pyridine N-Oxide",
                    productSummary = "Pyridine N-Oxide (Activates C4!)",
                    primaryReagent = "mCPBA",
                    conditions = "DCM, 0 °C → rt",
                    mechanismTag = "Oxidation",
                    regioOrStereoNote = "Converts pyridine into an activated substrate allowing clean C4-nitration.",
                    compatibilityClass = ReagentCompatibilityClass.ELECTROPHILIC_PERACID_MCPBA,
                    linkedReagentKeywords = listOf("mcpba")
                )
            )
            RingSystemType.FURAN_RING, RingSystemType.THIOPHENE_RING, RingSystemType.PYRROLE_RING -> {
                val isAlpha = easPos.favoredLevel == EasFavoredLevel.MAJOR_FAVORED
                val acidWarn = easPos.ringSystemType != RingSystemType.THIOPHENE_RING
                return listOf(
                    AdvisoryReactionOption(
                        id = "het5_nbs",
                        title = if (isAlpha) "Mild Bromination (α-C2/C5 Favored)" else "Bromination (Minor β-Position)",
                        productSummary = "Bromo-heterocycle",
                        primaryReagent = "NBS",
                        conditions = "DMF or THF, 0 °C → rt",
                        mechanismTag = "Mild EAS",
                        regioOrStereoNote = if (acidWarn) "Avoid harsh strong acids (HNO₃/H₂SO₄), which polymerize furan/pyrrole!" else null,
                        compatibilityClass = ReagentCompatibilityClass.RADICAL_NBS,
                        intrinsicFeasibility = if (isAlpha) FeasibilityLevel.FAVORED else FeasibilityLevel.CONDITIONAL,
                        linkedReagentKeywords = listOf("nbs")
                    ),
                    AdvisoryReactionOption(
                        id = "het5_vilsmeier",
                        title = "Vilsmeier–Haack Formylation → Aldehyde",
                        productSummary = "2-Formyl Heterocycle",
                        primaryReagent = "DMF / POCl₃",
                        conditions = "0 °C → 60 °C (then H₂O)",
                        mechanismTag = "Mild EAS Formylation",
                        compatibilityClass = ReagentCompatibilityClass.HALOGENATING_SOCL2_PBR3,
                        intrinsicFeasibility = if (isAlpha) FeasibilityLevel.FAVORED else FeasibilityLevel.CONDITIONAL,
                        linkedReagentKeywords = listOf("dmf", "pocl3", "vilsmeier")
                    )
                )
            }
            RingSystemType.INDOLE_RING -> {
                val isC3 = easPos.positionLabel == "C3"
                return listOf(
                    AdvisoryReactionOption(
                        id = "indole_vilsmeier",
                        title = if (isC3) "Vilsmeier–Haack Formylation (C3 Major)" else "Formylation (Not Favored Here)",
                        productSummary = "Indole-3-carboxaldehyde",
                        primaryReagent = "DMF / POCl₃",
                        conditions = "0 °C → rt (then NaOH/H₂O)",
                        mechanismTag = "EAS (C3-Selective)",
                        compatibilityClass = ReagentCompatibilityClass.HALOGENATING_SOCL2_PBR3,
                        intrinsicFeasibility = if (isC3) FeasibilityLevel.FAVORED else FeasibilityLevel.UNFAVORABLE_BLOCKED,
                        intrinsicNote = easPos.reactionNote,
                        linkedReagentKeywords = listOf("dmf", "pocl3", "vilsmeier")
                    ),
                    AdvisoryReactionOption(
                        id = "indole_bromination",
                        title = "Mild C3-Bromination",
                        productSummary = "3-Bromoindole",
                        primaryReagent = "NBS",
                        conditions = "DMF or THF, 0 °C",
                        mechanismTag = "Mild EAS",
                        compatibilityClass = ReagentCompatibilityClass.RADICAL_NBS,
                        intrinsicFeasibility = if (isC3) FeasibilityLevel.FAVORED else FeasibilityLevel.UNFAVORABLE_BLOCKED,
                        linkedReagentKeywords = listOf("nbs")
                    )
                )
            }
            else -> Unit
        }

        // Standard Benzene / Fused Benzenoid Rings
        val posFeasibility = when {
            easPos.isStericallyCrowded -> FeasibilityLevel.CONDITIONAL
            easPos.favoredLevel == EasFavoredLevel.MAJOR_FAVORED -> FeasibilityLevel.FAVORED
            easPos.favoredLevel == EasFavoredLevel.MINOR_COMPETING -> FeasibilityLevel.CONDITIONAL
            else -> FeasibilityLevel.UNFAVORABLE_BLOCKED
        }
        val verdictTag = when {
            easPos.isStericallyCrowded -> "Sterically Crowded — Low Yield"
            easPos.favoredLevel == EasFavoredLevel.MAJOR_FAVORED -> "Favored Major Position"
            easPos.favoredLevel == EasFavoredLevel.MINOR_COMPETING -> "Minor / Competing Position"
            else -> "Disfavored Position"
        }
        val isStronglyActivated = easPos.ringElectronicState == RingElectronicState.STRONGLY_ACTIVATED

        return buildList {
            add(
                AdvisoryReactionOption(
                    id = "eas_nitration",
                    title = "Nitration ($verdictTag)",
                    productSummary = "Nitroarene (Ar–NO₂)",
                    primaryReagent = "HNO₃ / H₂SO₄",
                    conditions = if (isStronglyActivated) "Dil. HNO₃, 0 °C" else "50–60 °C",
                    mechanismTag = "Electrophilic Aromatic Substitution",
                    regioOrStereoNote = easPos.directingSummary,
                    compatibilityClass = ReagentCompatibilityClass.STRONG_ACID_H2SO4,
                    intrinsicFeasibility = posFeasibility,
                    intrinsicNote = easPos.reactionNote,
                    linkedReagentKeywords = listOf("hno3", "h2so4", "nitration")
                )
            )
            add(
                AdvisoryReactionOption(
                    id = "eas_bromination",
                    title = "Bromination ($verdictTag)",
                    productSummary = "Aryl Bromide (Ar–Br)",
                    primaryReagent = if (isStronglyActivated) "Br₂ / AcOH (mild — no catalyst needed!)" else "Br₂ / FeBr₃",
                    conditions = "0 °C → rt",
                    mechanismTag = "Electrophilic Aromatic Substitution",
                    regioOrStereoNote = easPos.directingSummary,
                    compatibilityClass = ReagentCompatibilityClass.ELECTROPHILIC_HALOGEN_BR2,
                    intrinsicFeasibility = posFeasibility,
                    intrinsicNote = easPos.reactionNote,
                    linkedReagentKeywords = listOf("br2", "febr3")
                )
            )
            add(
                AdvisoryReactionOption(
                    id = "eas_chlorination",
                    title = "Chlorination ($verdictTag)",
                    productSummary = "Aryl Chloride (Ar–Cl)",
                    primaryReagent = "Cl₂ / FeCl₃",
                    conditions = "rt",
                    mechanismTag = "Electrophilic Aromatic Substitution",
                    regioOrStereoNote = easPos.directingSummary,
                    compatibilityClass = ReagentCompatibilityClass.ELECTROPHILIC_HALOGEN_BR2,
                    intrinsicFeasibility = posFeasibility,
                    linkedReagentKeywords = listOf("cl2", "fecl3")
                )
            )
            add(
                AdvisoryReactionOption(
                    id = "eas_sulfonation",
                    title = "Sulfonation ($verdictTag)",
                    productSummary = "Aryl Sulfonic Acid (Ar–SO₃H)",
                    primaryReagent = "SO₃ / H₂SO₄ (oleum)",
                    conditions = "rt → 80 °C (reversible!)",
                    mechanismTag = "Electrophilic Aromatic Substitution",
                    regioOrStereoNote = "Reversible blocking group; sterically sensitive (favors para over ortho).",
                    compatibilityClass = ReagentCompatibilityClass.STRONG_ACID_H2SO4,
                    intrinsicFeasibility = posFeasibility,
                    linkedReagentKeywords = listOf("h2so4", "so3", "sulfonation")
                )
            )
            add(
                AdvisoryReactionOption(
                    id = "eas_fc_acylation",
                    title = if (easPos.friedelCraftsBlocked) "Friedel–Crafts Acylation (Blocked)" else "Friedel–Crafts Acylation ($verdictTag)",
                    productSummary = "Aryl Ketone (Ar–COR)",
                    primaryReagent = "RCOCl / AlCl₃",
                    conditions = "Dry DCM, 0 °C → rt",
                    mechanismTag = "Friedel–Crafts EAS",
                    regioOrStereoNote = easPos.directingSummary,
                    compatibilityClass = ReagentCompatibilityClass.LEWIS_ACID_ALCL3,
                    intrinsicFeasibility = if (easPos.friedelCraftsBlocked) FeasibilityLevel.UNFAVORABLE_BLOCKED else posFeasibility,
                    intrinsicNote = easPos.friedelCraftsBlockReason ?: easPos.reactionNote,
                    linkedReagentKeywords = listOf("alcl3", "friedel")
                )
            )
            if (isStronglyActivated || easPos.ringElectronicState == RingElectronicState.MODERATELY_ACTIVATED) {
                add(
                    AdvisoryReactionOption(
                        id = "eas_vilsmeier",
                        title = "Vilsmeier–Haack Formylation → Aldehyde",
                        productSummary = "Aryl Aldehyde (Ar–CHO)",
                        primaryReagent = "DMF / POCl₃",
                        conditions = "0 °C → 60 °C (then H₂O)",
                        mechanismTag = "EAS Formylation",
                        compatibilityClass = ReagentCompatibilityClass.HALOGENATING_SOCL2_PBR3,
                        intrinsicFeasibility = posFeasibility,
                        linkedReagentKeywords = listOf("dmf", "pocl3", "vilsmeier")
                    )
                )
            }
        }
    }

    // --- 6. Special C–H & Michael β-Carbon Sites ---
    fun rulesForMichaelBeta(michael: MichaelAcceptorInfo): List<AdvisoryReactionOption> = listOf(
        AdvisoryReactionOption(
            id = "beta_gilman",
            title = "1,4-Conjugate Addition (Gilman Cuprate)",
            productSummary = "β-Substituted ${michael.ewgLabel}",
            primaryReagent = "1) R₂CuLi  2) H₃O⁺",
            conditions = "Dry Et₂O / THF, −78 °C → 0 °C",
            mechanismTag = "1,4-Conjugate Addition",
            compatibilityClass = ReagentCompatibilityClass.GILMAN_CUPRATE,
            linkedReagentKeywords = listOf("r2culi", "gilman", "cuprate")
        ),
        AdvisoryReactionOption(
            id = "beta_michael_enolate",
            title = "Michael Addition (Soft Enolate)",
            productSummary = "1,5-Dicarbonyl Adduct",
            primaryReagent = "Diethyl Malonate, NaOEt",
            conditions = "EtOH, rt → 50 °C",
            mechanismTag = "Michael Addition",
            compatibilityClass = ReagentCompatibilityClass.MILD_BASE_K2CO3,
            linkedReagentKeywords = listOf("naoet", "malonate")
        ),
        AdvisoryReactionOption(
            id = "beta_thiolate",
            title = "Thia-Michael Addition",
            productSummary = "β-Thioether ${michael.ewgLabel}",
            primaryReagent = "R–SH, Et₃N (cat.)",
            conditions = "DCM or EtOH, rt",
            mechanismTag = "1,4-Thia-Michael",
            compatibilityClass = ReagentCompatibilityClass.MILD_BASE_K2CO3,
            linkedReagentKeywords = listOf("et3n", "thiol")
        )
    )

    fun rulesForChSite(
        chSite: ChReactivitySite,
        hasHigherDegreeAliphatic: Boolean = false
    ): List<AdvisoryReactionOption> = when (chSite.type) {
        ChReactivityType.ACTIVE_METHYLENE_CH -> listOf(
            AdvisoryReactionOption(
                id = "act_ch_alkylation",
                title = "Mild Enolate Alkylation",
                productSummary = "α-Alkylated Active Methylene",
                primaryReagent = "1) K₂CO₃ or NaOEt  2) 1° R–Br",
                conditions = "DMF or EtOH, rt → 60 °C",
                mechanismTag = "Deprotonation + Sₙ2",
                regioOrStereoNote = "Highly acidic proton (${chSite.estimatedPkaRange}) deprotonates cleanly with mild base.",
                compatibilityClass = ReagentCompatibilityClass.MILD_BASE_K2CO3,
                linkedReagentKeywords = listOf("k2co3", "naoet")
            ),
            AdvisoryReactionOption(
                id = "act_ch_knoevenagel",
                title = "Knoevenagel Condensation → Conjugated Alkene",
                productSummary = "α,β-Unsaturated Dicarbonyl",
                primaryReagent = "R–CHO, cat. Piperidine",
                conditions = "EtOH / toluene, reflux",
                mechanismTag = "Condensation",
                compatibilityClass = ReagentCompatibilityClass.NEUTRAL_CONDENSATION,
                linkedReagentKeywords = listOf("knoevenagel", "piperidine")
            ),
            AdvisoryReactionOption(
                id = "act_ch_michael",
                title = "Michael Addition (As Donor)",
                productSummary = "1,5-Dicarbonyl Adduct",
                primaryReagent = "Enone / Acrylate, NaOEt (cat.)",
                conditions = "EtOH, rt → 50 °C",
                mechanismTag = "Michael Addition",
                compatibilityClass = ReagentCompatibilityClass.MILD_BASE_K2CO3,
                linkedReagentKeywords = listOf("naoet", "michael")
            )
        )
        ChReactivityType.ALPHA_ACIDIC_CH -> listOf(
            AdvisoryReactionOption(
                id = "alpha_lda_alkyl",
                title = "Kinetic Enolate Alkylation",
                productSummary = "α-Alkylated Product",
                primaryReagent = "1) LDA  2) R–Br / CH₃I",
                conditions = "Dry THF, −78 °C",
                mechanismTag = "Enolate Alkylation",
                regioOrStereoNote = chSite.kineticVsThermodynamicNote ?: "Est. pKa ${chSite.estimatedPkaRange}.",
                compatibilityClass = ReagentCompatibilityClass.STRONG_BASE_LDA,
                linkedReagentKeywords = listOf("lda")
            ),
            AdvisoryReactionOption(
                id = "alpha_aldol",
                title = "Aldol Reaction → β-Hydroxy Carbonyl",
                productSummary = "β-Hydroxy Carbonyl",
                primaryReagent = "1) LDA  2) R'CHO  3) H₃O⁺",
                conditions = "Dry THF, −78 °C",
                mechanismTag = "Aldol Addition",
                compatibilityClass = ReagentCompatibilityClass.STRONG_BASE_LDA,
                linkedReagentKeywords = listOf("lda", "aldol")
            ),
            AdvisoryReactionOption(
                id = "alpha_bromination",
                title = "Acid-Catalyzed α-Bromination",
                productSummary = "α-Bromo Carbonyl",
                primaryReagent = "Br₂ / AcOH",
                conditions = "Acetic acid, rt",
                mechanismTag = "Enol Bromination",
                compatibilityClass = ReagentCompatibilityClass.ELECTROPHILIC_HALOGEN_BR2,
                linkedReagentKeywords = listOf("br2")
            )
        )
        ChReactivityType.BENZYLIC_CH -> listOf(
            AdvisoryReactionOption(
                id = "benz_nbs",
                title = "Benzylic Bromination → Benzylic Bromide",
                productSummary = "Ar–CH(Br)–R",
                primaryReagent = "NBS, hν (or cat. AIBN)",
                conditions = "CCl₄ / MeCN, reflux",
                mechanismTag = "Free-Radical Substitution",
                compatibilityClass = ReagentCompatibilityClass.RADICAL_NBS,
                linkedReagentKeywords = listOf("nbs", "aibn")
            ),
            AdvisoryReactionOption(
                id = "benz_kmno4",
                title = "Benzylic Oxidation → Benzoic Acid",
                productSummary = "Ar–COOH",
                primaryReagent = "KMnO₄, Δ (then H₃O⁺)",
                conditions = "H₂O / t-BuOH, reflux",
                mechanismTag = "Exhaustive Oxidation",
                regioOrStereoNote = "Requires at least one benzylic C–H bond; cleaves longer alkyl side chains to –COOH.",
                compatibilityClass = ReagentCompatibilityClass.STRONG_OXIDANT_JONES_KMNO4,
                linkedReagentKeywords = listOf("kmno4")
            )
        )
        ChReactivityType.ALLYLIC_CH -> listOf(
            AdvisoryReactionOption(
                id = "allyl_nbs",
                title = "Allylic Bromination (Wohl–Ziegler)",
                productSummary = "Allylic Bromide",
                primaryReagent = "NBS, hν (or cat. AIBN)",
                conditions = "CCl₄, reflux",
                mechanismTag = "Free-Radical Substitution",
                compatibilityClass = ReagentCompatibilityClass.RADICAL_NBS,
                linkedReagentKeywords = listOf("nbs", "aibn")
            ),
            AdvisoryReactionOption(
                id = "allyl_seo2",
                title = "Allylic Oxidation → Allylic Alcohol",
                productSummary = "Allylic Alcohol (or Enal)",
                primaryReagent = "SeO₂",
                conditions = "Dioxane / EtOH, reflux",
                mechanismTag = "Riley Oxidation",
                compatibilityClass = ReagentCompatibilityClass.MILD_OXIDANT_DMP_SWERN,
                linkedReagentKeywords = listOf("seo2")
            )
        )
        ChReactivityType.ALIPHATIC_CH -> listOf(
            AdvisoryReactionOption(
                id = "aliph_br2",
                title = "Free-Radical Bromination (${chSite.degreeLabel} C–H)",
                productSummary = "${chSite.degreeLabel} Alkyl Bromide",
                primaryReagent = "Br₂, hν (or Δ)",
                conditions = "Selectivity: 3° ≫ 2° > 1°",
                mechanismTag = "Free-Radical Substitution",
                compatibilityClass = ReagentCompatibilityClass.ELECTROPHILIC_HALOGEN_BR2,
                intrinsicFeasibility = when {
                    chSite.degreeLabel == "3°" -> FeasibilityLevel.FAVORED
                    chSite.degreeLabel == "2°" -> FeasibilityLevel.CONDITIONAL
                    hasHigherDegreeAliphatic -> FeasibilityLevel.UNFAVORABLE_BLOCKED
                    else -> FeasibilityLevel.CONDITIONAL
                },
                intrinsicNote = chSite.note,
                linkedReagentKeywords = listOf("br2")
            )
        )
    }
}
