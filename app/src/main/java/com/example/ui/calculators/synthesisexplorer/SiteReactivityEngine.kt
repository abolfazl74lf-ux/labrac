package com.example.ui.calculators.synthesisexplorer

import com.example.data.reagents.ChemicalReagent

/**
 * Pure-Kotlin Site Reactivity & Whole-Molecule Chemoselectivity Engine.
 * Returns textbook-accurate Transform and Install options for any clicked [ReactiveSite],
 * cross-checked against ALL other functional groups on the molecule AND linked to
 * curated entries inside LabRAC's Reagent Selector database.
 */
object SiteReactivityEngine {

    private data class CandidateReaction(
        val id: String,
        val title: String,
        val reagentLabel: String,
        val conditions: String,
        val productName: String,
        val category: SiteReactionCategory,
        val explanation: String,
        val reagentKeyHint: String?,
        val mutationSpec: MutationSpec,
        val competesWith: Set<SiteType> = emptySet(),
        val isFriedelCrafts: Boolean = false,
        val isEasSubstitution: Boolean = false
    )

    fun analyzeSite(
        rawMolecule: SynthesisMolecule,
        selectedSite: ReactiveSite,
        allReagents: List<ChemicalReagent> = emptyList()
    ): SiteReactivityResult {
        val molecule = if (rawMolecule.atomProperties.isEmpty()) {
            MolSketchGraphAdapter.enrichProperties(rawMolecule)
        } else {
            rawMolecule
        }
        val allSites = SiteDetectorEngine.detectSites(molecule)
        val otherFunctionalSites = allSites.filter {
            !it.isChSite && it.id != selectedSite.id && it.primaryAtomId != selectedSite.primaryAtomId
        }
        val otherTypes = otherFunctionalSites.map { it.siteType }.toSet()

        val candidates = candidatesForSite(selectedSite, allSites)
        val evaluated = candidates.map { cand ->
            val linkedId = resolveLinkedReagentId(cand.reagentKeyHint, allReagents)
            val (status, note, competing) = evaluateSelectivity(
                cand = cand,
                selectedSite = selectedSite,
                otherTypes = otherTypes,
                allSites = allSites
            )
            SiteReactionOption(
                id = cand.id,
                title = cand.title,
                reagentLabel = cand.reagentLabel,
                conditions = cand.conditions,
                productName = cand.productName,
                category = cand.category,
                selectivityStatus = status,
                selectivityNote = note,
                competingGroups = competing,
                linkedReagentId = linkedId,
                explanation = cand.explanation,
                mutationSpec = cand.mutationSpec
            )
        }

        return SiteReactivityResult(
            selectedSite = selectedSite,
            transformOptions = evaluated.filter { it.category == SiteReactionCategory.TRANSFORM },
            installOptions = evaluated.filter { it.category == SiteReactionCategory.INSTALL }
        )
    }

    private fun evaluateSelectivity(
        cand: CandidateReaction,
        selectedSite: ReactiveSite,
        otherTypes: Set<SiteType>,
        allSites: List<ReactiveSite>
    ): Triple<SelectivityStatus, String, List<String>> {
        // 1. EAS aromatic ring position checks (Friedel-Crafts blocking & directing mismatch)
        if (cand.isEasSubstitution && selectedSite.easProfile != null) {
            val eas = selectedSite.easProfile
            if (cand.isFriedelCrafts && eas.friedelCraftsBlocked) {
                return Triple(
                    SelectivityStatus.BLOCKED_UNFAVORABLE,
                    eas.friedelCraftsBlockReason ?: "Friedel-Crafts reaction fails on this aromatic ring.",
                    emptyList()
                )
            }
            if (!eas.isFavoredPosition) {
                return Triple(
                    SelectivityStatus.BLOCKED_UNFAVORABLE,
                    "Disfavored position — ${eas.summary}",
                    emptyList()
                )
            }
            // Check competing easily-oxidized/reactive groups during harsh nitration/sulfonation
            val competingHits = otherTypes.intersect(cand.competesWith)
            if (competingHits.isNotEmpty()) {
                val names = competingHits.map { it.label }
                return Triple(
                    SelectivityStatus.CAUTION_COMPETING_GROUP,
                    "${cand.reagentLabel} may also react with ${names.joinToString(", ")} present on this molecule.",
                    names
                )
            }
            return Triple(
                SelectivityStatus.CHEMOSELECTIVE,
                "Favored position — ${eas.overallStatus}.",
                emptyList()
            )
        }

        // 2. Whole-molecule functional group chemoselectivity cross-check
        val hits = otherTypes.intersect(cand.competesWith)
        if (hits.isNotEmpty()) {
            val hitLabels = hits.map { it.label }.sorted()
            val message = buildString {
                append("${cand.reagentLabel} may also react with ${hitLabels.joinToString(", ")} present on this molecule")
                if (cand.id.contains("lialh4") && SiteType.ESTER in hits) {
                    append(" — consider NaBH₄ for selective ketone/aldehyde reduction.")
                } else {
                    append(" — protect competing group(s) or choose a milder reagent.")
                }
            }
            return Triple(SelectivityStatus.CAUTION_COMPETING_GROUP, message, hitLabels)
        }

        // 3. Special note for benzylic NBS vs allylic competition
        if (cand.id == "benzylic_nbs" && allSites.any { it.siteType == SiteType.ALLYLIC_CH }) {
            return Triple(
                SelectivityStatus.CAUTION_COMPETING_GROUP,
                "NBS / hν can also brominate the Allylic C–H site present on this molecule.",
                listOf("Allylic C–H")
            )
        }

        return Triple(
            SelectivityStatus.CHEMOSELECTIVE,
            "Chemoselective — compatible with all other functional groups detected in this molecule.",
            emptyList()
        )
    }

    private fun candidatesForSite(
        site: ReactiveSite,
        allSites: List<ReactiveSite>
    ): List<CandidateReaction> = when (site.siteType) {
        // --- PHENOL (NEVER suggest aliphatic PCC/DMP oxidation!) ---
        SiteType.PHENOL -> listOf(
            CandidateReaction(
                id = "phenol_williamson",
                title = "Williamson Etherification",
                reagentLabel = "K₂CO₃, CH₃I / R–Br",
                conditions = "DMF or acetone, 50–60 °C",
                productName = "Aryl Methyl Ether (Ar–OCH₃)",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Phenols (pKa ≈ 10) are cleanly deprotonated by mild base (K₂CO₃) to give phenoxide nucleophiles for O-alkylation.",
                reagentKeyHint = "k2co3",
                mutationSpec = MutationSpec.MethylateHeteroatom,
                competesWith = setOf(SiteType.CARBOXYLIC_ACID, SiteType.THIOL)
            ),
            CandidateReaction(
                id = "phenol_acylation",
                title = "O-Acylation (Phenyl Acetate)",
                reagentLabel = "Ac₂O / Et₃N (cat. DMAP)",
                conditions = "Dry DCM, 0 °C → rt",
                productName = "Phenyl Acetate Ester (Ar–OAc)",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Protects the phenolic –OH as an ester and tones down its strong ring activation before Friedel-Crafts or nitration.",
                reagentKeyHint = "ac2o",
                mutationSpec = MutationSpec.AcylateHeteroatom,
                competesWith = setOf(SiteType.PRIMARY_ALCOHOL, SiteType.SECONDARY_ALCOHOL, SiteType.PRIMARY_AMINE, SiteType.ANILINE)
            ),
            CandidateReaction(
                id = "phenol_triflation",
                title = "Aryl Triflation",
                reagentLabel = "Tf₂O / Pyridine",
                conditions = "Dry DCM, 0 °C, N₂",
                productName = "Aryl Triflate (Ar–OTf)",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Converts phenol into an excellent cross-coupling pseudohalide for Suzuki, Heck, or Buchwald–Hartwig reactions.",
                reagentKeyHint = "tscl",
                mutationSpec = MutationSpec.TriflateHeteroatom,
                competesWith = setOf(SiteType.PRIMARY_ALCOHOL, SiteType.SECONDARY_ALCOHOL, SiteType.PRIMARY_AMINE, SiteType.ANILINE)
            )
        )

        SiteType.PRIMARY_ALCOHOL -> listOf(
            CandidateReaction(
                id = "alc1_dmp",
                title = "Mild Oxidation to Aldehyde",
                reagentLabel = "DMP (or PCC)",
                conditions = "Dry DCM, rt, N₂",
                productName = "Aldehyde (R–CHO)",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Dess–Martin Periodinane (or PCC) stops cleanly at the aldehyde without over-oxidation to the carboxylic acid.",
                reagentKeyHint = "dmp",
                mutationSpec = MutationSpec.ChangeBondOrder(SynthesisBondOrder.DOUBLE),
                competesWith = setOf(SiteType.SECONDARY_ALCOHOL, SiteType.THIOL)
            ),
            CandidateReaction(
                id = "alc1_jones",
                title = "Strong Oxidation to Carboxylic Acid",
                reagentLabel = "Jones (CrO₃ / H₂SO₄) or KMnO₄",
                conditions = "Acetone / H₂O, 0 °C → rt",
                productName = "Carboxylic Acid (R–COOH)",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Aqueous acidic Cr(VI) oxidizes primary alcohols completely via the aldehyde hydrate to the carboxylic acid.",
                reagentKeyHint = "jones",
                mutationSpec = MutationSpec.OxidizePrimaryAlcoholToAcid,
                competesWith = setOf(SiteType.SECONDARY_ALCOHOL, SiteType.ALDEHYDE, SiteType.ALKENE, SiteType.PHENOL, SiteType.ANILINE, SiteType.THIOL)
            ),
            CandidateReaction(
                id = "alc1_socl2",
                title = "Chlorination (Alkyl Chloride)",
                reagentLabel = "SOCl₂ / Pyridine",
                conditions = "Dry DCM or neat, 0 °C → reflux",
                productName = "Alkyl Chloride (R–Cl)",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Converts –OH into a good leaving group with Sₙ2 substitution to give the primary alkyl chloride.",
                reagentKeyHint = "socl2",
                mutationSpec = MutationSpec.SwapTerminalAtom("Cl", setOf("O")),
                competesWith = setOf(SiteType.CARBOXYLIC_ACID, SiteType.SECONDARY_ALCOHOL, SiteType.TERTIARY_ALCOHOL)
            ),
            CandidateReaction(
                id = "alc1_pbr3",
                title = "Bromination (Alkyl Bromide)",
                reagentLabel = "PBr₃",
                conditions = "Et₂O or DCM, 0 °C → rt",
                productName = "Alkyl Bromide (R–Br)",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Cleanly converts 1° alcohols to alkyl bromides with minimal rearrangement.",
                reagentKeyHint = "pbr3",
                mutationSpec = MutationSpec.SwapTerminalAtom("Br", setOf("O")),
                competesWith = setOf(SiteType.SECONDARY_ALCOHOL, SiteType.TERTIARY_ALCOHOL)
            ),
            CandidateReaction(
                id = "alc1_tscl",
                title = "Tosylation",
                reagentLabel = "TsCl / Pyridine",
                conditions = "DCM, 0 °C",
                productName = "Alkyl Tosylate (R–OTs)",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Transforms –OH into a sulfonate leaving group while retaining stereochemistry at carbon.",
                reagentKeyHint = "tscl",
                mutationSpec = MutationSpec.TosylateHeteroatom,
                competesWith = setOf(SiteType.SECONDARY_ALCOHOL, SiteType.PHENOL, SiteType.PRIMARY_AMINE, SiteType.ANILINE)
            ),
            CandidateReaction(
                id = "alc1_esterify",
                title = "O-Acetylation / Esterification",
                reagentLabel = "Ac₂O / Et₃N (cat. DMAP)",
                conditions = "DCM, rt",
                productName = "Acetate Ester (R–OAc)",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Fast, neutral acylation of 1° alcohols with acetic anhydride.",
                reagentKeyHint = "ac2o",
                mutationSpec = MutationSpec.AcylateHeteroatom,
                competesWith = setOf(SiteType.PHENOL, SiteType.PRIMARY_AMINE, SiteType.ANILINE)
            )
        )

        SiteType.SECONDARY_ALCOHOL -> listOf(
            CandidateReaction(
                id = "alc2_dmp",
                title = "Oxidation to Ketone",
                reagentLabel = "DMP (or PCC / Swern)",
                conditions = "Dry DCM, rt",
                productName = "Ketone (R₂C=O)",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Mild, chemoselective oxidation of secondary alcohols to ketones under neutral/buffered conditions.",
                reagentKeyHint = "dmp",
                mutationSpec = MutationSpec.ChangeBondOrder(SynthesisBondOrder.DOUBLE),
                competesWith = setOf(SiteType.PRIMARY_ALCOHOL, SiteType.THIOL)
            ),
            CandidateReaction(
                id = "alc2_pbr3",
                title = "Bromination (Inversion)",
                reagentLabel = "PBr₃",
                conditions = "Et₂O, 0 °C → rt",
                productName = "2° Alkyl Bromide",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Proceeds with Sₙ2 inversion of configuration at the secondary carbon.",
                reagentKeyHint = "pbr3",
                mutationSpec = MutationSpec.SwapTerminalAtom("Br", setOf("O")),
                competesWith = setOf(SiteType.PRIMARY_ALCOHOL)
            ),
            CandidateReaction(
                id = "alc2_socl2",
                title = "Chlorination",
                reagentLabel = "SOCl₂ / Pyridine",
                conditions = "Dry DCM, 0 °C → rt",
                productName = "2° Alkyl Chloride",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Converts the secondary alcohol to an alkyl chloride with inversion when pyridine is present.",
                reagentKeyHint = "socl2",
                mutationSpec = MutationSpec.SwapTerminalAtom("Cl", setOf("O")),
                competesWith = setOf(SiteType.PRIMARY_ALCOHOL, SiteType.CARBOXYLIC_ACID)
            ),
            CandidateReaction(
                id = "alc2_dehydrate",
                title = "Acid-Catalyzed Dehydration",
                reagentLabel = "Conc. H₂SO₄, Δ",
                conditions = "Heat (Zaitsev elimination)",
                productName = "Alkene (C=C)",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "E1 elimination favoring the more substituted (Zaitsev) alkene product.",
                reagentKeyHint = "h2so4",
                mutationSpec = MutationSpec.DehydrateAlcoholToAlkene,
                competesWith = setOf(SiteType.TERTIARY_ALCOHOL, SiteType.EPOXIDE, SiteType.ESTER)
            )
        )

        SiteType.TERTIARY_ALCOHOL -> listOf(
            CandidateReaction(
                id = "alc3_dehydrate",
                title = "Dehydration to Alkene",
                reagentLabel = "H₂SO₄ / Δ (or POCl₃ / py)",
                conditions = "Mild heating",
                productName = "Substituted Alkene",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Tertiary alcohols dehydrate rapidly via a stabilized 3° carbocation (or E2 with POCl₃/py).",
                reagentKeyHint = "h2so4",
                mutationSpec = MutationSpec.DehydrateAlcoholToAlkene,
                competesWith = setOf(SiteType.EPOXIDE, SiteType.ESTER)
            ),
            CandidateReaction(
                id = "alc3_hx",
                title = "Sₙ1 Halogenation (HBr / HCl)",
                reagentLabel = "Conc. HBr or HCl",
                conditions = "rt, rapid reaction",
                productName = "3° Alkyl Halide",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Rapid Sₙ1 substitution via a tertiary carbocation gives the 3° halide.",
                reagentKeyHint = "hbr",
                mutationSpec = MutationSpec.SwapTerminalAtom("Br", setOf("O")),
                competesWith = setOf(SiteType.ALKENE, SiteType.EPOXIDE, SiteType.PRIMARY_AMINE)
            )
        )

        SiteType.KETONE -> listOf(
            CandidateReaction(
                id = "ketone_nabh4",
                title = "Chemoselective Reduction (NaBH₄)",
                reagentLabel = "NaBH₄",
                conditions = "MeOH or EtOH, 0 °C → rt",
                productName = "2° Alcohol",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Mild hydride donor reduces ketones & aldehydes rapidly while leaving esters, carboxylic acids, amides, and nitriles completely untouched.",
                reagentKeyHint = "nabh4",
                mutationSpec = MutationSpec.ReduceCarbonylToAlcohol,
                competesWith = setOf(SiteType.ALDEHYDE, SiteType.ACID_CHLORIDE)
            ),
            CandidateReaction(
                id = "ketone_lialh4",
                title = "Strong Hydride Reduction (LiAlH₄)",
                reagentLabel = "LiAlH₄",
                conditions = "1) Dry THF, 0 °C  2) H₃O⁺ workup",
                productName = "2° Alcohol",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Powerful nucleophilic hydride; reduces nearly all carbonyl derivatives, nitriles, and epoxides non-selectively.",
                reagentKeyHint = "lialh4",
                mutationSpec = MutationSpec.ReduceCarbonylToAlcohol,
                competesWith = setOf(SiteType.ESTER, SiteType.CARBOXYLIC_ACID, SiteType.AMIDE, SiteType.NITRILE, SiteType.ACID_CHLORIDE, SiteType.ALDEHYDE, SiteType.EPOXIDE, SiteType.NITRO, SiteType.ALKYL_HALIDE)
            ),
            CandidateReaction(
                id = "ketone_grignard",
                title = "Grignard Addition (R–MgBr)",
                reagentLabel = "1) CH₃MgBr  2) H₃O⁺",
                conditions = "Anhydrous THF/Et₂O, 0 °C",
                productName = "3° Alcohol",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Forms a new C–C bond to yield a tertiary alcohol; incompatible with protic groups (–OH, –NH, –COOH).",
                reagentKeyHint = "grignard",
                mutationSpec = MutationSpec.GrignardOnCarbonyl,
                competesWith = setOf(SiteType.ALDEHYDE, SiteType.ESTER, SiteType.ACID_CHLORIDE, SiteType.CARBOXYLIC_ACID, SiteType.PRIMARY_ALCOHOL, SiteType.SECONDARY_ALCOHOL, SiteType.TERTIARY_ALCOHOL, SiteType.PHENOL, SiteType.PRIMARY_AMINE, SiteType.ANILINE, SiteType.THIOL)
            ),
            CandidateReaction(
                id = "ketone_wittig",
                title = "Wittig Olefination",
                reagentLabel = "Ph₃P=CH₂ (Wittig Ylide)",
                conditions = "Dry THF, 0 °C → rt",
                productName = "Alkene (C=CH₂)",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Converts the carbonyl C=O directly into a regio-defined C=C double bond.",
                reagentKeyHint = "wittig",
                mutationSpec = MutationSpec.ReplaceCarbonylWithAlkene,
                competesWith = setOf(SiteType.ALDEHYDE, SiteType.ACID_CHLORIDE)
            ),
            CandidateReaction(
                id = "ketone_oxime",
                title = "Oxime / Imine Formation",
                reagentLabel = "NH₂OH·HCl / NaOAc",
                conditions = "EtOH / H₂O, pH 4–5",
                productName = "Oxime (C=NOH)",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Condensation with hydroxylamine yields a crystalline oxime derivative (precursor to Beckmann rearrangement).",
                reagentKeyHint = "nh2oh",
                mutationSpec = MutationSpec.ConvertCarbonylToOximeOrImine,
                competesWith = setOf(SiteType.ALDEHYDE)
            )
        )

        SiteType.ALDEHYDE -> listOf(
            CandidateReaction(
                id = "ald_nabh4",
                title = "Mild Reduction to 1° Alcohol",
                reagentLabel = "NaBH₄",
                conditions = "MeOH, 0 °C",
                productName = "1° Alcohol (R–CH₂OH)",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Selective reduction of aldehydes even in the presence of esters, amides, acids, and alkenes.",
                reagentKeyHint = "nabh4",
                mutationSpec = MutationSpec.ReduceCarbonylToAlcohol,
                competesWith = setOf(SiteType.KETONE, SiteType.ACID_CHLORIDE)
            ),
            CandidateReaction(
                id = "ald_lialh4",
                title = "Strong Reduction (LiAlH₄)",
                reagentLabel = "LiAlH₄",
                conditions = "1) Dry THF  2) H₃O⁺",
                productName = "1° Alcohol (R–CH₂OH)",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Strong hydride reducing agent — will also reduce esters, acids, amides, and nitriles elsewhere.",
                reagentKeyHint = "lialh4",
                mutationSpec = MutationSpec.ReduceCarbonylToAlcohol,
                competesWith = setOf(SiteType.ESTER, SiteType.CARBOXYLIC_ACID, SiteType.AMIDE, SiteType.NITRILE, SiteType.KETONE, SiteType.EPOXIDE, SiteType.NITRO)
            ),
            CandidateReaction(
                id = "ald_oxidize",
                title = "Pinnick / Jones Oxidation",
                reagentLabel = "NaClO₂ / H₂O₂ (Pinnick) or CrO₃",
                conditions = "t-BuOH / H₂O, buffer",
                productName = "Carboxylic Acid (R–COOH)",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Pinnick oxidation cleanly converts aldehydes to carboxylic acids with high functional-group tolerance.",
                reagentKeyHint = "jones",
                mutationSpec = MutationSpec.OxidizePrimaryAlcoholToAcid,
                competesWith = setOf(SiteType.PRIMARY_ALCOHOL, SiteType.SECONDARY_ALCOHOL, SiteType.THIOL)
            ),
            CandidateReaction(
                id = "ald_grignard",
                title = "Grignard Addition (R–MgBr)",
                reagentLabel = "1) CH₃MgBr  2) H₃O⁺",
                conditions = "Dry THF, 0 °C",
                productName = "2° Alcohol",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Adds a carbon nucleophile to the aldehyde carbonyl to build a secondary alcohol.",
                reagentKeyHint = "grignard",
                mutationSpec = MutationSpec.GrignardOnCarbonyl,
                competesWith = setOf(SiteType.KETONE, SiteType.ESTER, SiteType.ACID_CHLORIDE, SiteType.CARBOXYLIC_ACID, SiteType.PRIMARY_ALCOHOL, SiteType.SECONDARY_ALCOHOL, SiteType.PHENOL, SiteType.PRIMARY_AMINE, SiteType.ANILINE)
            ),
            CandidateReaction(
                id = "ald_wittig",
                title = "Wittig Olefination",
                reagentLabel = "Ph₃P=CH₂",
                conditions = "Dry THF, rt",
                productName = "Terminal Alkene",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Transforms the aldehyde directly into a terminal C=C alkene.",
                reagentKeyHint = "wittig",
                mutationSpec = MutationSpec.ReplaceCarbonylWithAlkene,
                competesWith = setOf(SiteType.KETONE)
            )
        )

        SiteType.ESTER -> listOf(
            CandidateReaction(
                id = "ester_lialh4",
                title = "Complete Reduction to 1° Alcohol",
                reagentLabel = "LiAlH₄",
                conditions = "1) Dry THF, 0 °C → rt  2) H₃O⁺",
                productName = "1° Alcohol (R–CH₂OH)",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Cleaves the ester completely down to the corresponding primary alcohol.",
                reagentKeyHint = "lialh4",
                mutationSpec = MutationSpec.ReduceEsterOrAcidToAlcohol,
                competesWith = setOf(SiteType.KETONE, SiteType.ALDEHYDE, SiteType.CARBOXYLIC_ACID, SiteType.AMIDE, SiteType.NITRILE, SiteType.EPOXIDE, SiteType.NITRO)
            ),
            CandidateReaction(
                id = "ester_dibal",
                title = "Partial Reduction to Aldehyde",
                reagentLabel = "DIBAL-H (1 eq, −78 °C)",
                conditions = "Dry DCM or toluene, −78 °C",
                productName = "Aldehyde (R–CHO)",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Bulky electrophilic hydride stops at the tetrahedral hemiacetal intermediate at −78 °C to give the aldehyde.",
                reagentKeyHint = "dibal-h",
                mutationSpec = MutationSpec.ChangeBondOrder(SynthesisBondOrder.DOUBLE),
                competesWith = setOf(SiteType.NITRILE, SiteType.ALDEHYDE, SiteType.KETONE)
            ),
            CandidateReaction(
                id = "ester_hydrolysis",
                title = "Saponification (Base Hydrolysis)",
                reagentLabel = "1) NaOH / H₂O  2) H₃O⁺",
                conditions = "MeOH/H₂O or THF/H₂O, rt–reflux",
                productName = "Carboxylic Acid (R–COOH)",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Irreversible alkaline cleavage of the ester followed by acid workup yields the free acid.",
                reagentKeyHint = "naoh",
                mutationSpec = MutationSpec.HydrolyzeToCarboxylicAcid,
                competesWith = setOf(SiteType.ACID_CHLORIDE, SiteType.AMIDE, SiteType.EPOXIDE)
            )
        )

        SiteType.CARBOXYLIC_ACID -> listOf(
            CandidateReaction(
                id = "acid_lialh4",
                title = "Reduction to 1° Alcohol",
                reagentLabel = "LiAlH₄ (or BH₃·THF)",
                conditions = "Dry THF, 0 °C → reflux",
                productName = "1° Alcohol (R–CH₂OH)",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "BH₃·THF reduces acids chemoselectively over esters; LiAlH₄ reduces nearly all carbonyl groups.",
                reagentKeyHint = "lialh4",
                mutationSpec = MutationSpec.ReduceEsterOrAcidToAlcohol,
                competesWith = setOf(SiteType.ESTER, SiteType.KETONE, SiteType.ALDEHYDE, SiteType.AMIDE, SiteType.NITRILE, SiteType.NITRO)
            ),
            CandidateReaction(
                id = "acid_socl2",
                title = "Conversion to Acid Chloride",
                reagentLabel = "SOCl₂ (cat. DMF)",
                conditions = "DCM or neat, reflux",
                productName = "Acid Chloride (R–COCl)",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Activates the acid to a highly electrophilic acyl chloride for acylation or Friedel-Crafts chemistry.",
                reagentKeyHint = "socl2",
                mutationSpec = MutationSpec.ConvertAcidToChloride,
                competesWith = setOf(SiteType.PRIMARY_ALCOHOL, SiteType.SECONDARY_ALCOHOL, SiteType.TERTIARY_ALCOHOL)
            ),
            CandidateReaction(
                id = "acid_fischer",
                title = "Fischer Esterification",
                reagentLabel = "MeOH / cat. H₂SO₄",
                conditions = "Reflux (Dean–Stark / excess MeOH)",
                productName = "Methyl Ester (R–COOMe)",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Acid-catalyzed equilibrium condensation with methanol.",
                reagentKeyHint = "h2so4",
                mutationSpec = MutationSpec.EsterifyCarboxylicAcid,
                competesWith = setOf(SiteType.ALKENE, SiteType.EPOXIDE, SiteType.TERTIARY_ALCOHOL)
            ),
            CandidateReaction(
                id = "acid_amide",
                title = "Amide Coupling (DCC / EDC)",
                reagentLabel = "R'NH₂, DCC / DMAP",
                conditions = "Dry DCM, rt",
                productName = "Amide (R–CONHR')",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Mild carbodiimide-mediated peptide/amide bond formation without harsh acid chloride conditions.",
                reagentKeyHint = "dcc",
                mutationSpec = MutationSpec.ConvertAcidToAmide,
                competesWith = setOf(SiteType.PRIMARY_AMINE, SiteType.SECONDARY_AMINE, SiteType.ANILINE)
            )
        )

        SiteType.ACID_CHLORIDE -> listOf(
            CandidateReaction(
                id = "acylcl_amide",
                title = "Amidation (Amine Acylation)",
                reagentLabel = "R'NH₂ / Et₃N",
                conditions = "DCM, 0 °C",
                productName = "Amide (R–CONHR')",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Fast nucleophilic acyl substitution with amine and base scavenger.",
                reagentKeyHint = "et3n",
                mutationSpec = MutationSpec.ConvertAcidToAmide,
                competesWith = setOf(SiteType.PRIMARY_ALCOHOL, SiteType.PHENOL)
            ),
            CandidateReaction(
                id = "acylcl_ester",
                title = "Esterification",
                reagentLabel = "MeOH / Pyridine",
                conditions = "DCM, 0 °C → rt",
                productName = "Methyl Ester (R–COOMe)",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Irreversible ester formation via acyl chloride.",
                reagentKeyHint = "pyridine",
                mutationSpec = MutationSpec.EsterifyCarboxylicAcid,
                competesWith = setOf(SiteType.PRIMARY_AMINE, SiteType.ANILINE, SiteType.PHENOL)
            ),
            CandidateReaction(
                id = "acylcl_hydrolyze",
                title = "Hydrolysis to Acid",
                reagentLabel = "H₂O / THF",
                conditions = "0 °C → rt",
                productName = "Carboxylic Acid (R–COOH)",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Clean hydrolysis to the free carboxylic acid.",
                reagentKeyHint = null,
                mutationSpec = MutationSpec.HydrolyzeToCarboxylicAcid
            )
        )

        SiteType.AMIDE -> listOf(
            CandidateReaction(
                id = "amide_lialh4",
                title = "Reduction to Amine",
                reagentLabel = "LiAlH₄",
                conditions = "Dry THF, reflux",
                productName = "Amine (R–CH₂NR₂)",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Deoxygenates the amide carbonyl cleanly to the corresponding amine.",
                reagentKeyHint = "lialh4",
                mutationSpec = MutationSpec.ReduceAmideToAmine,
                competesWith = setOf(SiteType.ESTER, SiteType.CARBOXYLIC_ACID, SiteType.KETONE, SiteType.ALDEHYDE, SiteType.NITRILE, SiteType.NITRO)
            ),
            CandidateReaction(
                id = "amide_hydrolysis",
                title = "Acidic Hydrolysis",
                reagentLabel = "6 M HCl, Δ",
                conditions = "Extended reflux",
                productName = "Carboxylic Acid + Amine Salt",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Requires vigorous heating because amides are strongly resonance-stabilized.",
                reagentKeyHint = "hcl",
                mutationSpec = MutationSpec.HydrolyzeToCarboxylicAcid,
                competesWith = setOf(SiteType.ESTER, SiteType.NITRILE, SiteType.EPOXIDE, SiteType.ALKENE)
            )
        )

        SiteType.ALKENE -> listOf(
            CandidateReaction(
                id = "alkene_epox",
                title = "Epoxidation (mCPBA)",
                reagentLabel = "mCPBA",
                conditions = "DCM, 0 °C → rt (syn)",
                productName = "Epoxide (Oxirane)",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Concerted Prilezhaev syn-epoxidation preserving alkene stereochemistry.",
                reagentKeyHint = "mcpba",
                mutationSpec = MutationSpec.EpoxidizeAlkene,
                competesWith = setOf(SiteType.KETONE, SiteType.ALDEHYDE, SiteType.THIOL)
            ),
            CandidateReaction(
                id = "alkene_h2",
                title = "Catalytic Hydrogenation",
                reagentLabel = "H₂ / Pd–C",
                conditions = "EtOAc or MeOH, 1 atm, rt (syn)",
                productName = "Alkane",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Syn addition of H₂ across the double bond.",
                reagentKeyHint = "pd-c",
                mutationSpec = MutationSpec.ChangeBondOrder(SynthesisBondOrder.SINGLE),
                competesWith = setOf(SiteType.ALKYNE, SiteType.NITRO, SiteType.ACID_CHLORIDE)
            ),
            CandidateReaction(
                id = "alkene_br2",
                title = "Bromination (Anti Addition)",
                reagentLabel = "Br₂",
                conditions = "DCM or CCl₄, 0 °C (anti)",
                productName = "Vicinal Dibromide",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Proceeds via a cyclic bromonium ion giving strict anti-dibromination.",
                reagentKeyHint = "br2",
                mutationSpec = MutationSpec.AddAcrossMultipleBond("Br", "Br"),
                competesWith = setOf(SiteType.ALKYNE, SiteType.PHENOL, SiteType.ANILINE)
            ),
            CandidateReaction(
                id = "alkene_hydroboration",
                title = "Hydroboration–Oxidation",
                reagentLabel = "1) BH₃·THF  2) H₂O₂ / NaOH",
                conditions = "THF, 0 °C → rt (Anti-Markovnikov, syn)",
                productName = "Less-Substituted Alcohol",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Installs –OH at the less hindered alkene carbon with syn stereoselectivity.",
                reagentKeyHint = "bh3",
                mutationSpec = MutationSpec.AddAcrossMultipleBond("H", "OH"),
                competesWith = setOf(SiteType.CARBOXYLIC_ACID, SiteType.ALDEHYDE, SiteType.KETONE)
            )
        )

        SiteType.ALKYNE -> listOf(
            CandidateReaction(
                id = "alkyne_lindlar",
                title = "Partial Hydrogenation (cis)",
                reagentLabel = "H₂ / Lindlar Catalyst",
                conditions = "EtOAc, 1 atm (syn → Z-alkene)",
                productName = "cis-Alkene (Z)",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Poisoned Pd/CaCO₃ catalyst stops cleanly at the cis (Z) alkene.",
                reagentKeyHint = "lindlar",
                mutationSpec = MutationSpec.ChangeBondOrder(SynthesisBondOrder.DOUBLE),
                competesWith = setOf(SiteType.NITRO)
            ),
            CandidateReaction(
                id = "alkyne_dissolving_metal",
                title = "Dissolving Metal Reduction (trans)",
                reagentLabel = "Na / NH₃ (l)",
                conditions = "−78 °C → −33 °C (anti → E-alkene)",
                productName = "trans-Alkene (E)",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Single-electron transfer reduction delivers the trans (E) alkene selectively.",
                reagentKeyHint = "na_nh3",
                mutationSpec = MutationSpec.ChangeBondOrder(SynthesisBondOrder.DOUBLE),
                competesWith = setOf(SiteType.KETONE, SiteType.ALDEHYDE, SiteType.ESTER, SiteType.NITRO, SiteType.ALKYL_HALIDE)
            ),
            CandidateReaction(
                id = "alkyne_full_h2",
                title = "Full Hydrogenation",
                reagentLabel = "H₂ / Pd–C (excess)",
                conditions = "MeOH, rt",
                productName = "Alkane",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Complete reduction of triple bond to alkane.",
                reagentKeyHint = "pd-c",
                mutationSpec = MutationSpec.ChangeBondOrder(SynthesisBondOrder.SINGLE),
                competesWith = setOf(SiteType.ALKENE, SiteType.NITRO)
            )
        )

        SiteType.ALKYL_HALIDE -> listOf(
            CandidateReaction(
                id = "rx_oh",
                title = "Hydrolysis (Sₙ2 to Alcohol)",
                reagentLabel = "NaOH / H₂O (DMSO)",
                conditions = "Mild heating (best for 1°/2°)",
                productName = "Alcohol (R–OH)",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Replaces halide with –OH; 3° substrates undergo E2 elimination instead.",
                reagentKeyHint = "naoh",
                mutationSpec = MutationSpec.SwapTerminalAtom("O", setOf("F", "Cl", "Br", "I")),
                competesWith = setOf(SiteType.ESTER, SiteType.ACID_CHLORIDE)
            ),
            CandidateReaction(
                id = "rx_cyanide",
                title = "Nitrile Substitution (Kolbe)",
                reagentLabel = "NaCN or KCN",
                conditions = "DMSO or DMF, rt–60 °C",
                productName = "Nitrile (R–C≡N)",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Sₙ2 homologation extending the carbon chain by one carbon.",
                reagentKeyHint = "kcn",
                mutationSpec = MutationSpec.AttachSubstituent("CN"),
                competesWith = setOf(SiteType.ACID_CHLORIDE, SiteType.EPOXIDE)
            ),
            CandidateReaction(
                id = "rx_azide",
                title = "Azide Substitution",
                reagentLabel = "NaN₃",
                conditions = "DMF, 50 °C (Sₙ2 inversion)",
                productName = "Alkyl Azide (R–N₃)",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Clean Sₙ2 precursor to primary amines (Staudinger/reduction) or click chemistry.",
                reagentKeyHint = "nan3",
                mutationSpec = MutationSpec.SwapTerminalAtom("N", setOf("F", "Cl", "Br", "I")),
                competesWith = setOf(SiteType.ACID_CHLORIDE)
            ),
            CandidateReaction(
                id = "rx_elim",
                title = "E2 Elimination (Hofmann)",
                reagentLabel = "t-BuOK",
                conditions = "t-BuOH or THF, rt–Δ",
                productName = "Alkene (C=C)",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Bulky strong base favors the less hindered (Hofmann) alkene.",
                reagentKeyHint = "tbuok",
                mutationSpec = MutationSpec.NoOp,
                competesWith = setOf(SiteType.ESTER, SiteType.ACID_CHLORIDE)
            )
        )

        SiteType.ARYL_HALIDE -> listOf(
            CandidateReaction(
                id = "arx_suzuki",
                title = "Suzuki–Miyaura Cross-Coupling",
                reagentLabel = "R–B(OH)₂, Pd(PPh₃)₄ / K₂CO₃",
                conditions = "THF / H₂O or dioxane, 80 °C, N₂",
                productName = "Biaryl / Coupled Arene (Ar–R)",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Broadly functional-group-tolerant Pd-catalyzed C(sp²)–C(sp²) bond formation.",
                reagentKeyHint = "pd_pph3",
                mutationSpec = MutationSpec.CrossCoupleAryl
            ),
            CandidateReaction(
                id = "arx_grignard",
                title = "Aryl Grignard Formation",
                reagentLabel = "Mg⁰, cat. I₂",
                conditions = "Anhydrous THF, reflux, N₂",
                productName = "Aryl-MgX Reagent",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Converts Ar–Br/I into a nucleophilic organomagnesium reagent; incompatible with protic/carbonyl groups.",
                reagentKeyHint = "grignard",
                mutationSpec = MutationSpec.NoOp,
                competesWith = setOf(SiteType.ALDEHYDE, SiteType.KETONE, SiteType.ESTER, SiteType.CARBOXYLIC_ACID, SiteType.PRIMARY_ALCOHOL, SiteType.SECONDARY_ALCOHOL, SiteType.PHENOL, SiteType.NITRO)
            ),
            CandidateReaction(
                id = "arx_buchwald",
                title = "Buchwald–Hartwig Amination",
                reagentLabel = "R'NH₂, Pd₂(dba)₃ / BINAP / NaOt-Bu",
                conditions = "Toluene, 90 °C, N₂",
                productName = "Aryl Amine (Ar–NHR')",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Catalytic C–N coupling of aryl halides with amines.",
                reagentKeyHint = "pd_pph3",
                mutationSpec = MutationSpec.SwapTerminalAtom("N", setOf("Cl", "Br", "I"))
            )
        )

        SiteType.NITRO -> listOf(
            CandidateReaction(
                id = "nitro_h2",
                title = "Catalytic Reduction to Aniline",
                reagentLabel = "H₂ / Pd–C",
                conditions = "EtOH or EtOAc, 1–3 atm, rt",
                productName = "Aniline (Ar–NH₂)",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Clean, high-yielding reduction of nitroarenes to anilines.",
                reagentKeyHint = "pd-c",
                mutationSpec = MutationSpec.ReduceNitroToAmine,
                competesWith = setOf(SiteType.ALKENE, SiteType.ALKYNE, SiteType.ARYL_HALIDE)
            ),
            CandidateReaction(
                id = "nitro_sncl2",
                title = "Chemoselective Reduction (SnCl₂)",
                reagentLabel = "SnCl₂·2H₂O (or Fe / NH₄Cl)",
                conditions = "EtOH, 70 °C",
                productName = "Aniline (Ar–NH₂)",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Reduces –NO₂ selectively while tolerating aryl halides, alkenes, esters, and ketones.",
                reagentKeyHint = "sncl2",
                mutationSpec = MutationSpec.ReduceNitroToAmine
            )
        )

        SiteType.NITRILE -> listOf(
            CandidateReaction(
                id = "nitrile_lialh4",
                title = "Reduction to 1° Amine",
                reagentLabel = "LiAlH₄",
                conditions = "Dry THF, 0 °C → rt, H₂O workup",
                productName = "1° Amine (R–CH₂NH₂)",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Complete reduction of C≡N triple bond to the primary amine.",
                reagentKeyHint = "lialh4",
                mutationSpec = MutationSpec.ReduceNitrileToAmine,
                competesWith = setOf(SiteType.ESTER, SiteType.CARBOXYLIC_ACID, SiteType.KETONE, SiteType.ALDEHYDE, SiteType.AMIDE)
            ),
            CandidateReaction(
                id = "nitrile_hydrolysis",
                title = "Hydrolysis to Carboxylic Acid",
                reagentLabel = "6 M HCl or NaOH / H₂O, Δ",
                conditions = "Reflux",
                productName = "Carboxylic Acid (R–COOH)",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Converts the nitrile carbon into a carboxylic acid via the amide intermediate.",
                reagentKeyHint = "hcl",
                mutationSpec = MutationSpec.HydrolyzeToCarboxylicAcid,
                competesWith = setOf(SiteType.ESTER, SiteType.AMIDE)
            )
        )

        SiteType.ANILINE -> listOf(
            CandidateReaction(
                id = "aniline_acylate",
                title = "N-Acetylation (Acetanilide)",
                reagentLabel = "Ac₂O / Pyridine",
                conditions = "DCM or H₂O, 0 °C → rt",
                productName = "Acetanilide (Ar–NHAc)",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Protects the amine and attenuates strong ring activation so subsequent EAS gives clean mono-substitution.",
                reagentKeyHint = "ac2o",
                mutationSpec = MutationSpec.AcylateHeteroatom,
                competesWith = setOf(SiteType.PHENOL, SiteType.PRIMARY_ALCOHOL, SiteType.SECONDARY_ALCOHOL)
            ),
            CandidateReaction(
                id = "aniline_diazonium",
                title = "Diazotization (Sandmeyer Entry)",
                reagentLabel = "NaNO₂ / HCl",
                conditions = "0–5 °C (aqueous)",
                productName = "Arenediazonium Salt (Ar–N₂⁺)",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Versatile intermediate convertible to Ar–Cl, Ar–Br, Ar–CN, Ar–OH, or Ar–I via Sandmeyer chemistry.",
                reagentKeyHint = "nano2",
                mutationSpec = MutationSpec.NoOp
            )
        )

        SiteType.PRIMARY_AMINE, SiteType.SECONDARY_AMINE -> listOf(
            CandidateReaction(
                id = "amine_acylate",
                title = "N-Acylation to Amide",
                reagentLabel = "Ac₂O or RCOCl / Et₃N",
                conditions = "DCM, 0 °C → rt",
                productName = "Amide (R–NHAc)",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Protects the nucleophilic amine as a neutral amide.",
                reagentKeyHint = "ac2o",
                mutationSpec = MutationSpec.AcylateHeteroatom,
                competesWith = setOf(SiteType.PHENOL, SiteType.PRIMARY_ALCOHOL)
            ),
            CandidateReaction(
                id = "amine_reductive_amination",
                title = "Reductive Alkylation",
                reagentLabel = "R'CHO, NaBH(OAc)₃ (STAB)",
                conditions = "DCE, AcOH, rt",
                productName = "Higher-Order Amine",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Mild, chemoselective reductive amination avoiding over-alkylation.",
                reagentKeyHint = "stab",
                mutationSpec = MutationSpec.MethylateHeteroatom,
                competesWith = setOf(SiteType.ALDEHYDE, SiteType.KETONE)
            )
        )

        SiteType.ETHER -> listOf(
            CandidateReaction(
                id = "ether_cleave",
                title = "Acidic Cleavage (HBr / HI)",
                reagentLabel = "Conc. HBr or HI, Δ",
                conditions = "Reflux",
                productName = "Alcohol / Phenol + Alkyl Halide",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Cleaves C–O ether bonds (aryl ethers selectively yield phenol + alkyl halide).",
                reagentKeyHint = "hbr",
                mutationSpec = MutationSpec.NoOp,
                competesWith = setOf(SiteType.ESTER, SiteType.AMIDE, SiteType.ALKENE)
            )
        )

        SiteType.EPOXIDE -> listOf(
            CandidateReaction(
                id = "epoxide_open_nu",
                title = "Nucleophilic Ring Opening",
                reagentLabel = "Nu⁻ (e.g., NaOMe, NaN₃, or R–MgBr)",
                conditions = "Less-hindered carbon attack (anti)",
                productName = "β-Substituted Alcohol",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Relieves 3-membered ring strain with strict anti stereoselectivity.",
                reagentKeyHint = "grignard",
                mutationSpec = MutationSpec.NoOp,
                competesWith = setOf(SiteType.ALKYL_HALIDE, SiteType.ACID_CHLORIDE)
            )
        )

        SiteType.THIOL -> listOf(
            CandidateReaction(
                id = "thiol_alkylate",
                title = "S-Alkylation (Thioether)",
                reagentLabel = "K₂CO₃, CH₃I / R–Br",
                conditions = "DMF or EtOH, rt",
                productName = "Sulfide (R–S–CH₃)",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Thiolates are highly nucleophilic soft bases that alkylate cleanly even with weak bases.",
                reagentKeyHint = "k2co3",
                mutationSpec = MutationSpec.MethylateHeteroatom
            )
        )

        // --- CLICKABLE C–H & RING POSITION INSTALL OPTIONS ---
        SiteType.AROMATIC_CH -> {
            val isActivatedRing = site.easProfile?.isActivated == true
            val hasPhenolOrAniline = allSites.any { it.siteType == SiteType.PHENOL || it.siteType == SiteType.ANILINE }
            listOf(
                CandidateReaction(
                    id = "eas_nitration",
                    title = "Install –NO₂ (Nitration)",
                    reagentLabel = if (hasPhenolOrAniline) "Dilute HNO₃" else "Conc. HNO₃ / H₂SO₄",
                    conditions = if (hasPhenolOrAniline) "0–20 °C (avoid polynitration)" else "50 °C",
                    productName = "Nitroarene (Ar–NO₂)",
                    category = SiteReactionCategory.INSTALL,
                    explanation = "Generates nitronium ion (NO₂⁺) for electrophilic aromatic substitution.",
                    reagentKeyHint = "hno3",
                    mutationSpec = MutationSpec.AttachSubstituent("NO2"),
                    competesWith = if (hasPhenolOrAniline) emptySet() else setOf(SiteType.ALKENE, SiteType.THIOL),
                    isEasSubstitution = true
                ),
                CandidateReaction(
                    id = "eas_bromination",
                    title = "Install –Br (Bromination)",
                    reagentLabel = if (hasPhenolOrAniline) "Br₂ (mild, no Lewis acid)" else "Br₂ / FeBr₃",
                    conditions = if (hasPhenolOrAniline) "DCM or AcOH, 0 °C" else "rt–40 °C",
                    productName = "Aryl Bromide (Ar–Br)",
                    category = SiteReactionCategory.INSTALL,
                    explanation = if (hasPhenolOrAniline) "Strongly activated phenols/anilines react readily with Br₂ without needing FeBr₃." else "FeBr₃ polarizes Br₂ to generate the electrophilic brominating species.",
                    reagentKeyHint = "br2",
                    mutationSpec = MutationSpec.AttachSubstituent("Br"),
                    competesWith = setOf(SiteType.ALKENE, SiteType.ALKYNE),
                    isEasSubstitution = true
                ),
                CandidateReaction(
                    id = "eas_chlorination",
                    title = "Install –Cl (Chlorination)",
                    reagentLabel = "Cl₂ / FeCl₃",
                    conditions = "Dry DCM, rt",
                    productName = "Aryl Chloride (Ar–Cl)",
                    category = SiteReactionCategory.INSTALL,
                    explanation = "Electrophilic aromatic chlorination using FeCl₃ Lewis acid catalyst.",
                    reagentKeyHint = "cl2",
                    mutationSpec = MutationSpec.AttachSubstituent("Cl"),
                    competesWith = setOf(SiteType.ALKENE, SiteType.ALKYNE),
                    isEasSubstitution = true
                ),
                CandidateReaction(
                    id = "eas_fc_acylation",
                    title = "Install –COCH₃ (Friedel–Crafts)",
                    reagentLabel = "AcCl / AlCl₃",
                    conditions = "1) Dry DCM, 0 °C → rt  2) H₂O",
                    productName = "Aryl Ketone (Ar–COCH₃)",
                    category = SiteReactionCategory.INSTALL,
                    explanation = "Forms an acylium ion (CH₃CO⁺) to install an acetyl group cleanly without polyalkylation.",
                    reagentKeyHint = "alcl3",
                    mutationSpec = MutationSpec.AttachSubstituent("COCH3"),
                    isFriedelCrafts = true,
                    isEasSubstitution = true
                ),
                CandidateReaction(
                    id = "eas_sulfonation",
                    title = "Install –SO₃H (Sulfonation)",
                    reagentLabel = "H₂SO₄ / SO₃ (oleum)",
                    conditions = "rt–80 °C (reversible)",
                    productName = "Aryl Sulfonic Acid (Ar–SO₃H)",
                    category = SiteReactionCategory.INSTALL,
                    explanation = "Reversible electrophilic sulfonation — often used as a removable blocking group.",
                    reagentKeyHint = "h2so4",
                    mutationSpec = MutationSpec.AttachSubstituent("SO3H"),
                    competesWith = setOf(SiteType.ALKENE, SiteType.PRIMARY_ALCOHOL, SiteType.SECONDARY_ALCOHOL),
                    isEasSubstitution = true
                ),
                CandidateReaction(
                    id = "eas_formylation",
                    title = "Install –CHO (Formylation)",
                    reagentLabel = if (isActivatedRing) "POCl₃ / DMF (Vilsmeier–Haack)" else "CO / HCl / AlCl₃ (Gattermann–Koch)",
                    conditions = "Dry solvent, 0–60 °C, H₂O workup",
                    productName = "Aryl Aldehyde (Ar–CHO)",
                    category = SiteReactionCategory.INSTALL,
                    explanation = if (isActivatedRing) "Vilsmeier–Haack cleanly formylates electron-rich aromatic rings." else "Gattermann–Koch formylates benzene/alkylbenzenes under high pressure.",
                    reagentKeyHint = "alcl3",
                    mutationSpec = MutationSpec.AttachSubstituent("CHO"),
                    isFriedelCrafts = !isActivatedRing,
                    isEasSubstitution = true
                )
            )
        }

        SiteType.BENZYLIC_CH -> listOf(
            CandidateReaction(
                id = "benzylic_nbs",
                title = "Benzylic Bromination (–Br)",
                reagentLabel = "NBS / AIBN (or hν)",
                conditions = "CCl₄ or DCE, reflux",
                productName = "Benzylic Bromide (Ar–C(Br)–)",
                category = SiteReactionCategory.INSTALL,
                explanation = "Free-radical substitution selectively targets the resonance-stabilized benzylic C–H bond.",
                reagentKeyHint = "nbs",
                mutationSpec = MutationSpec.AttachSubstituent("Br")
            ),
            CandidateReaction(
                id = "benzylic_kmno4",
                title = "Side-Chain Oxidation (→ –COOH)",
                reagentLabel = "KMnO₄ / H₂O, Δ",
                conditions = "Reflux, then H₃O⁺ workup",
                productName = "Benzoic Acid (Ar–COOH)",
                category = SiteReactionCategory.TRANSFORM,
                explanation = "Oxidizes any benzylic carbon bearing at least one C–H bond all the way to a benzoic acid.",
                reagentKeyHint = "kmno4",
                mutationSpec = MutationSpec.OxidizeBenzylicToAcid,
                competesWith = setOf(SiteType.PRIMARY_ALCOHOL, SiteType.SECONDARY_ALCOHOL, SiteType.ALDEHYDE, SiteType.ALKENE, SiteType.PHENOL, SiteType.ANILINE)
            )
        )

        SiteType.ALLYLIC_CH -> listOf(
            CandidateReaction(
                id = "allylic_nbs",
                title = "Allylic Bromination (–Br)",
                reagentLabel = "NBS / AIBN (or hν)",
                conditions = "CCl₄, reflux (Wohl–Ziegler)",
                productName = "Allylic Bromide",
                category = SiteReactionCategory.INSTALL,
                explanation = "Maintains low Br₂ concentration to favor radical allylic substitution over electrophilic addition to C=C.",
                reagentKeyHint = "nbs",
                mutationSpec = MutationSpec.AttachSubstituent("Br")
            )
        )

        SiteType.ALPHA_ACIDIC_CH, SiteType.ACTIVE_METHYLENE -> listOf(
            CandidateReaction(
                id = "alpha_alkylate",
                title = "α-Methylation / Alkylation (–CH₃)",
                reagentLabel = if (site.siteType == SiteType.ACTIVE_METHYLENE) "1) K₂CO₃ or NaOEt  2) CH₃I" else "1) LDA  2) CH₃I",
                conditions = "Dry THF, −78 °C → rt",
                productName = "α-Methylated Product",
                category = SiteReactionCategory.INSTALL,
                explanation = if (site.siteType == SiteType.ACTIVE_METHYLENE) "Doubly stabilized active methylene deprotonates with mild base for clean alkylation." else "LDA forms the kinetic enolate irreversibly for clean α-alkylation.",
                reagentKeyHint = "lda",
                mutationSpec = MutationSpec.AttachSubstituent("CH3"),
                competesWith = setOf(SiteType.PRIMARY_ALCOHOL, SiteType.SECONDARY_ALCOHOL, SiteType.PHENOL, SiteType.CARBOXYLIC_ACID)
            ),
            CandidateReaction(
                id = "alpha_brominate",
                title = "α-Bromination (–Br)",
                reagentLabel = "Br₂ / AcOH",
                conditions = "Acetic acid, rt (acid-catalyzed)",
                productName = "α-Bromo Carbonyl",
                category = SiteReactionCategory.INSTALL,
                explanation = "Acid-catalyzed enolization prevents polybromination and installs one –Br atom at the α-carbon.",
                reagentKeyHint = "br2",
                mutationSpec = MutationSpec.AttachSubstituent("Br"),
                competesWith = setOf(SiteType.ALKENE, SiteType.PHENOL, SiteType.ANILINE)
            ),
            CandidateReaction(
                id = "alpha_aldol",
                title = "Aldol Addition (–CH(OH)R)",
                reagentLabel = "1) LDA  2) R'CHO  3) H₃O⁺",
                conditions = "Dry THF, −78 °C",
                productName = "β-Hydroxy Carbonyl",
                category = SiteReactionCategory.INSTALL,
                explanation = "Classic C–C bond-forming reaction adding the α-enolate onto an aldehyde electrophile.",
                reagentKeyHint = "lda",
                mutationSpec = MutationSpec.AttachSubstituent("CHO"),
                competesWith = setOf(SiteType.PRIMARY_ALCOHOL, SiteType.PHENOL, SiteType.CARBOXYLIC_ACID)
            )
        )

        SiteType.ALIPHATIC_CH -> listOf(
            CandidateReaction(
                id = "aliphatic_br2",
                title = "Radical Bromination (–Br)",
                reagentLabel = "Br₂ / hν (or Δ)",
                conditions = "Selectivity: 3° ≫ 2° > 1°",
                productName = "Alkyl Bromide (R–Br)",
                category = SiteReactionCategory.INSTALL,
                explanation = "Endothermic H-abstraction transition state follows Hammond's postulate, giving strong selectivity for 3° (or 2° over 1°) C–H bonds.",
                reagentKeyHint = "br2",
                mutationSpec = MutationSpec.AttachSubstituent("Br"),
                competesWith = setOf(SiteType.BENZYLIC_CH, SiteType.ALLYLIC_CH, SiteType.ALKENE, SiteType.PHENOL)
            )
        )
    }

    private fun resolveLinkedReagentId(hint: String?, allReagents: List<ChemicalReagent>): String? {
        if (hint.isNullOrBlank() || allReagents.isEmpty()) return hint
        val normalized = hint.lowercase()
        allReagents.firstOrNull { it.id.equals(normalized, ignoreCase = true) }?.let { return it.id }
        allReagents.firstOrNull {
            it.formula.lowercase().contains(normalized) ||
                it.name.lowercase().contains(normalized) ||
                (it.commonName?.lowercase()?.contains(normalized) == true)
        }?.let { return it.id }
        return null
    }
}
