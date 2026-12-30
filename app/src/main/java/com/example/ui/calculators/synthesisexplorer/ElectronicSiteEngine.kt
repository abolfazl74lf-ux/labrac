package com.example.ui.calculators.synthesisexplorer

enum class StericHindrance(val label: String) {
    UNHINDERED("Unhindered"),
    MODERATE("Moderate"),
    HINDERING_TERTIARY_OR_NEOPENTYL("Sterically Hindered (3° / Neopentyl)")
}

enum class ChReactivityType(val label: String) {
    ACTIVE_METHYLENE_CH("Active Methylene C–H"),
    ALPHA_ACIDIC_CH("α-Acidic C–H"),
    BENZYLIC_CH("Benzylic C–H"),
    ALLYLIC_CH("Allylic C–H"),
    ALIPHATIC_CH("Aliphatic C–H")
}

data class ChReactivitySite(
    val atomId: Int,
    val type: ChReactivityType,
    val degreeLabel: String,
    val estimatedPkaRange: String,
    val note: String,
    val hasCompetingAlphaPosition: Boolean = false,
    val kineticVsThermodynamicNote: String? = null,
    val isBenzylic: Boolean = false,
    val isAllylic: Boolean = false
)

data class MostAcidicProtonInfo(
    val atomId: Int,
    val groupLabel: String,
    val estimatedPkaValue: Double,
    val pkaRangeLabel: String,
    val explanation: String
)

data class MichaelAcceptorInfo(
    val alkeneBondId: Int,
    val alphaCarbonId: Int,
    val betaCarbonId: Int,
    val ewgGroupType: FunctionalGroupType,
    val ewgLabel: String,
    val carbonylCarbonId: Int? = null
)

data class ConjugatedDieneInfo(
    val bond1Id: Int,
    val bond2Id: Int,
    val atomIds: List<Int>,
    val note: String = "Conjugated diene: supports 1,2 vs 1,4 addition and Diels–Alder (4+2) cycloaddition"
)

data class ElectronicAnalysisReport(
    val functionalGroupReport: FunctionalGroupReport,
    val michaelAcceptors: List<MichaelAcceptorInfo>,
    val conjugatedDienes: List<ConjugatedDieneInfo>,
    val michaelBetaAtomIds: Set<Int>,
    val conjugatedCarbonylAtomIds: Set<Int>,
    val chSites: List<ChReactivitySite>,
    val easPositions: List<EasPositionAnalysis>,
    val mostAcidicProton: MostAcidicProtonInfo?,
    val stericByAtomId: Map<Int, StericHindrance>,
    val competingAlphaKetonePairs: Map<Int, List<Int>>
)

/**
 * Conjugated system analyzer detecting α,β-unsaturated Michael acceptors
 * (enones, enals, enoates, acrylamides, acrylonitriles, nitroalkenes) and
 * conjugated dienes (C=C–C=C).
 */
object ConjugationAnalyzer {

    private val CARBONYL_EWG_TYPES = setOf(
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
        FunctionalGroupType.ACYL_HALIDE
    )

    fun analyze(
        molecule: PerceivedMolecule,
        fgReport: FunctionalGroupReport
    ): Pair<List<MichaelAcceptorInfo>, List<ConjugatedDieneInfo>> {
        val adj = buildAdjacency(molecule)

        // Map each EWG attachment atom (carbonyl C, nitrile C, or nitro N) -> FunctionalGroup
        val ewgByAnchor = mutableMapOf<Int, DetectedFunctionalGroup>()
        for (g in fgReport.groups) {
            when {
                g.type in CARBONYL_EWG_TYPES -> ewgByAnchor[g.anchorAtomId] = g
                g.type == FunctionalGroupType.NITRILE -> ewgByAnchor[g.anchorAtomId] = g
                g.type == FunctionalGroupType.NITRO -> ewgByAnchor[g.anchorAtomId] = g
            }
        }

        val michaels = mutableListOf<MichaelAcceptorInfo>()
        for (bond in molecule.localizedAlkeneBonds) {
            val a1 = molecule.atomById(bond.atom1Id) ?: continue
            val a2 = molecule.atomById(bond.atom2Id) ?: continue

            val ewgOn1 = adj[a1.atomId].orEmpty().firstOrNull { (nb, b) ->
                b.bondId != bond.bondId && isSingleLike(b) && nb.atomId in ewgByAnchor
            }?.first?.let { ewgByAnchor[it.atomId] }

            val ewgOn2 = adj[a2.atomId].orEmpty().firstOrNull { (nb, b) ->
                b.bondId != bond.bondId && isSingleLike(b) && nb.atomId in ewgByAnchor
            }?.first?.let { ewgByAnchor[it.atomId] }

            if (ewgOn1 != null && ewgOn2 == null) {
                michaels += MichaelAcceptorInfo(
                    alkeneBondId = bond.bondId,
                    alphaCarbonId = a1.atomId,
                    betaCarbonId = a2.atomId,
                    ewgGroupType = ewgOn1.type,
                    ewgLabel = ewgOn1.displayName,
                    carbonylCarbonId = if (ewgOn1.type in CARBONYL_EWG_TYPES) ewgOn1.anchorAtomId else null
                )
            } else if (ewgOn2 != null && ewgOn1 == null) {
                michaels += MichaelAcceptorInfo(
                    alkeneBondId = bond.bondId,
                    alphaCarbonId = a2.atomId,
                    betaCarbonId = a1.atomId,
                    ewgGroupType = ewgOn2.type,
                    ewgLabel = ewgOn2.displayName,
                    carbonylCarbonId = if (ewgOn2.type in CARBONYL_EWG_TYPES) ewgOn2.anchorAtomId else null
                )
            } else if (ewgOn1 != null && ewgOn2 != null) {
                // Doubly activated Michael acceptor (e.g., fumarate/maleate)
                michaels += MichaelAcceptorInfo(
                    alkeneBondId = bond.bondId,
                    alphaCarbonId = a1.atomId,
                    betaCarbonId = a2.atomId,
                    ewgGroupType = ewgOn1.type,
                    ewgLabel = ewgOn1.displayName,
                    carbonylCarbonId = if (ewgOn1.type in CARBONYL_EWG_TYPES) ewgOn1.anchorAtomId else null
                )
            }
        }

        // Conjugated dienes (C=C–C=C)
        val dienes = mutableListOf<ConjugatedDieneInfo>()
        val seenPairs = mutableSetOf<Set<Int>>()
        val alkeneBonds = molecule.localizedAlkeneBonds
        for (i in alkeneBonds.indices) {
            val b1 = alkeneBonds[i]
            for (j in i + 1 until alkeneBonds.size) {
                val b2 = alkeneBonds[j]
                val ends1 = listOf(b1.atom1Id, b1.atom2Id)
                val ends2 = listOf(b2.atom1Id, b2.atom2Id)
                var match: List<Int>? = null
                for (u in ends1) {
                    for (v in ends2) {
                        val bridge = adj[u].orEmpty().firstOrNull { (nb, b) -> nb.atomId == v && isSingleLike(b) }
                        if (bridge != null) {
                            val uOuter = if (u == b1.atom1Id) b1.atom2Id else b1.atom1Id
                            val vOuter = if (v == b2.atom1Id) b2.atom2Id else b2.atom1Id
                            match = listOf(uOuter, u, v, vOuter)
                            break
                        }
                    }
                    if (match != null) break
                }
                if (match != null) {
                    val key = setOf(b1.bondId, b2.bondId)
                    if (key !in seenPairs) {
                        seenPairs.add(key)
                        dienes += ConjugatedDieneInfo(b1.bondId, b2.bondId, match)
                    }
                }
            }
        }

        return michaels to dienes
    }

    private fun isSingleLike(bond: PerceivedBond): Boolean =
        !bond.isAromatic && (
            bond.rawOrder == SynthesisBondOrder.SINGLE ||
                bond.rawOrder == SynthesisBondOrder.WEDGE_UP ||
                bond.rawOrder == SynthesisBondOrder.WEDGE_DOWN
            )

    private fun buildAdjacency(molecule: PerceivedMolecule): Map<Int, List<Pair<PerceivedAtom, PerceivedBond>>> {
        val map = mutableMapOf<Int, MutableList<Pair<PerceivedAtom, PerceivedBond>>>()
        for (a in molecule.atoms) map[a.atomId] = mutableListOf()
        for (b in molecule.bonds) {
            val a1 = molecule.atomById(b.atom1Id) ?: continue
            val a2 = molecule.atomById(b.atom2Id) ?: continue
            map[a1.atomId]?.add(a2 to b)
            map[a2.atomId]?.add(a1 to b)
        }
        return map
    }
}

/**
 * Master Step 5 Electronic Environment, Conjugation, Sterics, C–H pKa &
 * Aromatic EAS Analyzer.
 */
object ElectronicSiteEngine {

    private val EWG_GROUP_TYPES = setOf(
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
        FunctionalGroupType.NITRILE,
        FunctionalGroupType.NITRO,
        FunctionalGroupType.SULFONE,
        FunctionalGroupType.SULFONATE_ESTER
    )

    fun analyze(rawMolecule: SynthesisMolecule): ElectronicAnalysisReport {
        val fgReport = FunctionalGroupRegistryEngine.analyze(rawMolecule)
        return analyze(fgReport)
    }

    fun analyze(fgReport: FunctionalGroupReport): ElectronicAnalysisReport {
        val molecule = fgReport.perceivedMolecule
        val adj = buildAdjacency(molecule)

        val (michaels, dienes) = ConjugationAnalyzer.analyze(molecule, fgReport)
        val easPositions = AromaticEasAnalyzer.analyzeAll(molecule, fgReport.aromaticRings)

        // Map EWG anchor atoms -> group
        val ewgByAnchor = mutableMapOf<Int, DetectedFunctionalGroup>()
        for (g in fgReport.groups) {
            if (g.type in EWG_GROUP_TYPES) {
                ewgByAnchor[g.anchorAtomId] = g
            }
        }

        // Detect ketones with TWO competing sp3 α-positions carrying H
        val competingAlphaMap = mutableMapOf<Int, List<Int>>()
        for (g in fgReport.groups.filter { it.type == FunctionalGroupType.KETONE }) {
            val alphaCarbons = adj[g.anchorAtomId].orEmpty()
                .map { it.first }
                .filter { it.element == "C" && !it.isAromatic && it.hybridization == Hybridization.SP3 && it.implicitHydrogens >= 1 }
                .map { it.atomId }
                .distinct()
            if (alphaCarbons.size >= 2) {
                competingAlphaMap[g.anchorAtomId] = alphaCarbons
            }
        }

        // Classify C–H reactivity sites on every sp3 carbon with implicit H >= 1
        val chSites = mutableListOf<ChReactivitySite>()
        for (atom in molecule.atoms) {
            if (atom.element != "C" || atom.isAromatic || atom.hybridization != Hybridization.SP3 || atom.implicitHydrogens < 1) {
                continue
            }
            val heavyNeighbors = adj[atom.atomId].orEmpty().map { it.first }.filter { it.element != "H" }
            val attachedEwgs = heavyNeighbors.mapNotNull { ewgByAnchor[it.atomId] }.distinctBy { it.id }
            val isBenzylic = heavyNeighbors.any { it.isAromatic }
            val isAllylic = heavyNeighbors.any { nb ->
                adj[nb.atomId].orEmpty().any { (_, b) -> b.isLocalizedAlkene }
            }
            val cDeg = heavyNeighbors.count { it.element == "C" }
            val degLabel = when {
                cDeg >= 3 -> "3°"
                cDeg == 2 -> "2°"
                else -> "1°"
            }

            val site = when {
                attachedEwgs.size >= 2 -> {
                    val hasKetone = attachedEwgs.any { it.type == FunctionalGroupType.KETONE || it.type == FunctionalGroupType.ALDEHYDE }
                    val esterCount = attachedEwgs.count { it.type == FunctionalGroupType.ESTER || it.type == FunctionalGroupType.LACTONE }
                    val pka = when {
                        esterCount >= 2 -> "≈ 13"
                        hasKetone && esterCount >= 1 -> "≈ 11"
                        hasKetone -> "≈ 9"
                        else -> "≈ 9–13"
                    }
                    ChReactivitySite(
                        atomId = atom.atomId,
                        type = ChReactivityType.ACTIVE_METHYLENE_CH,
                        degreeLabel = degLabel,
                        estimatedPkaRange = pka,
                        note = "Flanked by ${attachedEwgs.size} EWGs (${attachedEwgs.joinToString(", ") { it.displayName }})${if (isBenzylic) " & benzylic" else ""} — easily deprotonated by mild base (NaOEt, K₂CO₃).",
                        isBenzylic = isBenzylic,
                        isAllylic = isAllylic
                    )
                }
                attachedEwgs.size == 1 -> {
                    val ewg = attachedEwgs.single()
                    val pka = when (ewg.type) {
                        FunctionalGroupType.NITRO -> "≈ 10"
                        FunctionalGroupType.KETONE, FunctionalGroupType.ALDEHYDE -> "≈ 19–20"
                        else -> "≈ 25"
                    }
                    val competingKey = competingAlphaMap.entries.firstOrNull { atom.atomId in it.value }
                    val hasCompeting = competingKey != null
                    val dualTag = buildString {
                        if (isBenzylic) append(" & Benzylic")
                        if (isAllylic) append(" & Allylic")
                    }
                    ChReactivitySite(
                        atomId = atom.atomId,
                        type = ChReactivityType.ALPHA_ACIDIC_CH,
                        degreeLabel = degLabel,
                        estimatedPkaRange = pka,
                        note = "α to ${ewg.displayName}$dualTag — enolate/carbanion${if (isBenzylic) " and benzylic radical" else ""} formation site.",
                        hasCompetingAlphaPosition = hasCompeting,
                        kineticVsThermodynamicNote = if (hasCompeting) {
                            "Two competing α-positions: kinetic base (LDA, −78 °C) favors the less substituted α-C; thermodynamic base (NaOEt/NaH) favors the more substituted α-C."
                        } else {
                            null
                        },
                        isBenzylic = isBenzylic,
                        isAllylic = isAllylic
                    )
                }
                isBenzylic -> ChReactivitySite(
                    atomId = atom.atomId,
                    type = ChReactivityType.BENZYLIC_CH,
                    degreeLabel = degLabel,
                    estimatedPkaRange = "≈ 41",
                    note = "Benzylic C–H: resonance-stabilized radical/cation hotspot (NBS/hν bromination or KMnO₄ oxidation).",
                    isBenzylic = true,
                    isAllylic = isAllylic
                )
                isAllylic -> ChReactivitySite(
                    atomId = atom.atomId,
                    type = ChReactivityType.ALLYLIC_CH,
                    degreeLabel = degLabel,
                    estimatedPkaRange = "≈ 43",
                    note = "Allylic C–H: favored for NBS/hν allylic bromination or SeO₂ oxidation.",
                    isBenzylic = false,
                    isAllylic = true
                )
                else -> ChReactivitySite(
                    atomId = atom.atomId,
                    type = ChReactivityType.ALIPHATIC_CH,
                    degreeLabel = degLabel,
                    estimatedPkaRange = "≈ 50",
                    note = when (cDeg) {
                        3 -> "3° Aliphatic C–H: most selective position for free-radical bromination (Br₂/hν)."
                        2 -> "2° Aliphatic C–H: moderately unreactive except under forcing radical conditions."
                        else -> "1° Aliphatic C–H: essentially inert under mild reaction conditions."
                    }
                )
            }
            chSites += site
        }

        // Compute steric hindrance for every carbon atom
        val stericByAtomId = mutableMapOf<Int, StericHindrance>()
        for (atom in molecule.atoms.filter { it.element == "C" }) {
            val cNeighbors = adj[atom.atomId].orEmpty()
                .map { it.first }
                .filter { it.element == "C" }
            val maxBetaBranching = cNeighbors.maxOfOrNull { beta ->
                adj[beta.atomId].orEmpty().count { (n2, _) -> n2.atomId != atom.atomId && n2.element != "H" }
            } ?: 0
            val hindrance = when {
                cNeighbors.size >= 3 || maxBetaBranching >= 3 -> StericHindrance.HINDERING_TERTIARY_OR_NEOPENTYL
                cNeighbors.size == 2 || maxBetaBranching == 2 -> StericHindrance.MODERATE
                else -> StericHindrance.UNHINDERED
            }
            stericByAtomId[atom.atomId] = hindrance
        }

        val mostAcidic = computeMostAcidicProton(fgReport, chSites)

        return ElectronicAnalysisReport(
            functionalGroupReport = fgReport,
            michaelAcceptors = michaels,
            conjugatedDienes = dienes,
            michaelBetaAtomIds = michaels.map { it.betaCarbonId }.toSet(),
            conjugatedCarbonylAtomIds = michaels.mapNotNull { it.carbonylCarbonId }.toSet(),
            chSites = chSites,
            easPositions = easPositions,
            mostAcidicProton = mostAcidic,
            stericByAtomId = stericByAtomId,
            competingAlphaKetonePairs = competingAlphaMap
        )
    }

    private fun computeMostAcidicProton(
        fgReport: FunctionalGroupReport,
        chSites: List<ChReactivitySite>
    ): MostAcidicProtonInfo? {
        val candidates = mutableListOf<MostAcidicProtonInfo>()

        for (g in fgReport.groups) {
            when (g.type) {
                FunctionalGroupType.SULFONIC_ACID ->
                    candidates += MostAcidicProtonInfo(g.anchorAtomId, "Sulfonic Acid (–SO₃H)", -2.0, "≈ −2", "Very strong organic acid; deprotonated by water.")
                FunctionalGroupType.CARBOXYLIC_ACID -> if (g.subClass?.contains("Carboxylate") != true) {
                    candidates += MostAcidicProtonInfo(g.anchorAtomId, "Carboxylic Acid (–COOH)", 4.5, "≈ 4–5", "Deprotonated by NaHCO₃, Na₂CO₃, or NaOH.")
                }
                FunctionalGroupType.IMIDE ->
                    candidates += MostAcidicProtonInfo(g.anchorAtomId, "Imide (–CO–NH–CO–)", 9.5, "≈ 9–10", "Resonance-stabilized imide anion; deprotonated by K₂CO₃.")
                FunctionalGroupType.PHENOL ->
                    candidates += MostAcidicProtonInfo(g.anchorAtomId, "Phenol (Ar–OH)", 10.0, "≈ 10", "Deprotonated by NaOH (not NaHCO₃).")
                FunctionalGroupType.THIOL ->
                    candidates += MostAcidicProtonInfo(g.anchorAtomId, "Thiol (–SH)", 10.5, "≈ 10–11", "More acidic than alcohols; readily forms thiolate nucleophile.")
                FunctionalGroupType.PRIMARY_ALCOHOL, FunctionalGroupType.SECONDARY_ALCOHOL, FunctionalGroupType.TERTIARY_ALCOHOL ->
                    candidates += MostAcidicProtonInfo(g.anchorAtomId, "${g.displayName} (–OH)", 16.0, "≈ 16–18", "Requires strong base (NaH, Na metal, or LDA).")
                FunctionalGroupType.TERMINAL_ALKYNE ->
                    candidates += MostAcidicProtonInfo(g.anchorAtomId, "Terminal Alkyne (–C≡CH)", 25.0, "≈ 25", "Deprotonated cleanly by NaNH₂, n-BuLi, or Grignard.")
                FunctionalGroupType.PRIMARY_AMINE, FunctionalGroupType.SECONDARY_AMINE ->
                    candidates += MostAcidicProtonInfo(g.anchorAtomId, "${g.displayName} (–NH)", 35.0, "≈ 35", "Very weakly acidic proton; requires organolithium base.")
                else -> Unit
            }
        }

        for (ch in chSites) {
            when (ch.type) {
                ChReactivityType.ACTIVE_METHYLENE_CH -> {
                    val num = when {
                        ch.estimatedPkaRange.contains("13") -> 13.0
                        ch.estimatedPkaRange.contains("11") -> 11.0
                        else -> 9.0
                    }
                    candidates += MostAcidicProtonInfo(ch.atomId, "Active Methylene C–H", num, ch.estimatedPkaRange, ch.note)
                }
                ChReactivityType.ALPHA_ACIDIC_CH -> {
                    val num = when {
                        ch.estimatedPkaRange.contains("10") -> 10.0
                        ch.estimatedPkaRange.contains("19") -> 19.5
                        else -> 25.0
                    }
                    candidates += MostAcidicProtonInfo(ch.atomId, "α-Acidic C–H", num, ch.estimatedPkaRange, ch.note)
                }
                else -> Unit
            }
        }

        return candidates.minByOrNull { it.estimatedPkaValue }
    }

    private fun buildAdjacency(molecule: PerceivedMolecule): Map<Int, List<Pair<PerceivedAtom, PerceivedBond>>> {
        val map = mutableMapOf<Int, MutableList<Pair<PerceivedAtom, PerceivedBond>>>()
        for (a in molecule.atoms) map[a.atomId] = mutableListOf()
        for (b in molecule.bonds) {
            val a1 = molecule.atomById(b.atom1Id) ?: continue
            val a2 = molecule.atomById(b.atom2Id) ?: continue
            map[a1.atomId]?.add(a2 to b)
            map[a2.atomId]?.add(a1 to b)
        }
        return map
    }
}
