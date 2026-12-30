package com.example.ui.calculators.synthesisexplorer

/**
 * Part 1 of LabRAC's Exhaustive Functional Group Detector:
 * Strict priority-ordered oxygen & carbonyl perception built on [PerceivedMolecule].
 *
 * Every carbonyl and oxygen center is claimed once by its highest-priority parent
 * motif so compound groups (e.g., -COOH, -COOR, -CONR2, acetals, epoxides, carbamates)
 * are NEVER double-counted as simpler ketones, alcohols, or ethers.
 */
object OxygenCarbonylDetector {

    private val ACYL_HALOGENS = setOf("Cl", "Br", "F")

    fun detect(
        molecule: PerceivedMolecule,
        context: ClaimedAtomContext = ClaimedAtomContext()
    ): List<DetectedFunctionalGroup> {
        val adj = buildAdjacency(molecule)
        val carbonyls = findCandidateCarbonyls(molecule, adj)

        // Strict descending structural complexity order
        detectAnhydrides(molecule, adj, carbonyls, context)            // 1
        detectAcylHalides(molecule, adj, carbonyls, context)           // 2
        detectCarboxylicAcids(molecule, adj, carbonyls, context)       // 3
        detectCarbamatesUreasCarbonates(molecule, adj, carbonyls, context) // 4
        detectEstersAndLactones(molecule, adj, carbonyls, context)     // 5
        detectImidesLactamsAmides(molecule, adj, carbonyls, context)   // 6
        detectThioesters(molecule, adj, carbonyls, context)            // 7
        detectAldehydes(molecule, adj, carbonyls, context)             // 8
        detectKetones(molecule, adj, carbonyls, context)               // 9
        detectAcetalsAndHemiacetals(molecule, adj, context)            // 10
        detectEpoxides(molecule, adj, context)                         // 11
        detectPeroxides(molecule, adj, context)                        // 12
        detectPhenols(molecule, adj, context)                          // 13
        detectEnols(molecule, adj, context)                            // 14
        detectAlcohols(molecule, adj, context)                         // 15
        detectSilylEthers(molecule, adj, context)                      // 16
        detectEthers(molecule, adj, context)                           // 17

        return context.detectedGroups.toList()
    }

    private data class CarbonylCenter(
        val carbon: PerceivedAtom,
        val oxygen: PerceivedAtom,
        val coBond: PerceivedBond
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

    private fun findCandidateCarbonyls(
        molecule: PerceivedMolecule,
        adj: Map<Int, List<Pair<PerceivedAtom, PerceivedBond>>>
    ): List<CarbonylCenter> {
        val result = mutableListOf<CarbonylCenter>()
        for (atom in molecule.atoms) {
            if (atom.element != "C" || atom.isAromatic) continue
            val doubleO = adj[atom.atomId].orEmpty().firstOrNull { (nb, b) ->
                nb.element == "O" && !b.isAromatic && b.rawOrder == SynthesisBondOrder.DOUBLE
            } ?: continue
            result.add(CarbonylCenter(carbon = atom, oxygen = doubleO.first, coBond = doubleO.second))
        }
        return result.sortedBy { it.carbon.atomId }
    }

    private fun heavyOtherNeighbors(
        atomId: Int,
        excludeBondId: Int,
        adj: Map<Int, List<Pair<PerceivedAtom, PerceivedBond>>>
    ): List<Pair<PerceivedAtom, PerceivedBond>> =
        adj[atomId].orEmpty().filter { (nb, b) -> b.bondId != excludeBondId && nb.element != "H" }

    private fun isSingleLike(bond: PerceivedBond): Boolean =
        !bond.isAromatic && (
            bond.rawOrder == SynthesisBondOrder.SINGLE ||
                bond.rawOrder == SynthesisBondOrder.WEDGE_UP ||
                bond.rawOrder == SynthesisBondOrder.WEDGE_DOWN
            )

    private fun hasAlphaBetaUnsaturation(
        carbonylCarbon: PerceivedAtom,
        adj: Map<Int, List<Pair<PerceivedAtom, PerceivedBond>>>
    ): Boolean = adj[carbonylCarbon.atomId].orEmpty().any { (alpha, bondToAlpha) ->
        alpha.element == "C" && !alpha.isAromatic && isSingleLike(bondToAlpha) &&
            adj[alpha.atomId].orEmpty().any { (_, b2) -> b2.isLocalizedAlkene }
    }

    // 1. Anhydride: R-C(=O)-O-C(=O)-R' (cyclic or acyclic)
    private fun detectAnhydrides(
        molecule: PerceivedMolecule,
        adj: Map<Int, List<Pair<PerceivedAtom, PerceivedBond>>>,
        carbonyls: List<CarbonylCenter>,
        ctx: ClaimedAtomContext
    ) {
        val carbonylByCarbon = carbonyls.associateBy { it.carbon.atomId }
        for (oAtom in molecule.atoms) {
            if (oAtom.element != "O" || oAtom.isAromatic || ctx.isOxygenClaimed(oAtom.atomId)) continue
            val singleNeighbors = adj[oAtom.atomId].orEmpty()
                .filter { (nb, b) -> nb.element == "C" && isSingleLike(b) }
            if (singleNeighbors.size != 2) continue

            val (c1Atom, b1) = singleNeighbors[0]
            val (c2Atom, b2) = singleNeighbors[1]
            val k1 = carbonylByCarbon[c1Atom.atomId] ?: continue
            val k2 = carbonylByCarbon[c2Atom.atomId] ?: continue
            if (ctx.isCarbonylClaimed(k1.carbon.atomId) || ctx.isCarbonylClaimed(k2.carbon.atomId)) continue
            if (ctx.isOxygenClaimed(k1.oxygen.atomId) || ctx.isOxygenClaimed(k2.oxygen.atomId)) continue

            val isCyclic = oAtom.ringIds.any { it in c1Atom.ringIds && it in c2Atom.ringIds }
            ctx.claimedOxygenIds.addAll(listOf(oAtom.atomId, k1.oxygen.atomId, k2.oxygen.atomId))
            ctx.claimedCarbonylCarbonIds.addAll(listOf(k1.carbon.atomId, k2.carbon.atomId))

            ctx.record(
                DetectedFunctionalGroup(
                    id = ctx.nextId("anhydride"),
                    type = FunctionalGroupType.ANHYDRIDE,
                    displayName = if (isCyclic) "Cyclic Anhydride" else "Anhydride",
                    coreAtomIds = setOf(k1.carbon.atomId, k1.oxygen.atomId, oAtom.atomId, k2.carbon.atomId, k2.oxygen.atomId),
                    anchorAtomId = oAtom.atomId,
                    bondIds = setOf(k1.coBond.bondId, b1.bondId, b2.bondId, k2.coBond.bondId),
                    subClass = if (isCyclic) "Cyclic Anhydride" else "Acyclic"
                )
            )
        }
    }

    // 2. Acyl Halide: R-C(=O)-X (X = Cl, Br, F)
    private fun detectAcylHalides(
        molecule: PerceivedMolecule,
        adj: Map<Int, List<Pair<PerceivedAtom, PerceivedBond>>>,
        carbonyls: List<CarbonylCenter>,
        ctx: ClaimedAtomContext
    ) {
        for (k in carbonyls) {
            if (ctx.isCarbonylClaimed(k.carbon.atomId) || ctx.isOxygenClaimed(k.oxygen.atomId)) continue
            val others = heavyOtherNeighbors(k.carbon.atomId, k.coBond.bondId, adj)
            val hal = others.firstOrNull { (nb, b) ->
                nb.element in ACYL_HALOGENS && isSingleLike(b) && !ctx.isHalogenClaimed(nb.atomId)
            } ?: continue
            val (halAtom, halBond) = hal
            ctx.claimedCarbonylCarbonIds.add(k.carbon.atomId)
            ctx.claimedOxygenIds.add(k.oxygen.atomId)
            ctx.claimedHalogenIds.add(halAtom.atomId)

            val label = when (halAtom.element) {
                "Cl" -> "Acid Chloride"
                "Br" -> "Acid Bromide"
                "F" -> "Acid Fluoride"
                else -> "Acyl Halide"
            }
            ctx.record(
                DetectedFunctionalGroup(
                    id = ctx.nextId("acyl_halide"),
                    type = FunctionalGroupType.ACYL_HALIDE,
                    displayName = label,
                    coreAtomIds = setOf(k.carbon.atomId, k.oxygen.atomId, halAtom.atomId),
                    anchorAtomId = k.carbon.atomId,
                    bondIds = setOf(k.coBond.bondId, halBond.bondId),
                    subClass = halAtom.element
                )
            )
        }
    }

    // 3. Carboxylic Acid: R-C(=O)-OH (excludes carbamic/carbonic acids where other substituent is N or O)
    private fun detectCarboxylicAcids(
        molecule: PerceivedMolecule,
        adj: Map<Int, List<Pair<PerceivedAtom, PerceivedBond>>>,
        carbonyls: List<CarbonylCenter>,
        ctx: ClaimedAtomContext
    ) {
        for (k in carbonyls) {
            if (ctx.isCarbonylClaimed(k.carbon.atomId) || ctx.isOxygenClaimed(k.oxygen.atomId)) continue
            val others = heavyOtherNeighbors(k.carbon.atomId, k.coBond.bondId, adj)
            val singleOs = others.filter { (nb, b) ->
                nb.element == "O" && isSingleLike(b) && !ctx.isOxygenClaimed(nb.atomId)
            }
            val singleNs = others.filter { (nb, b) ->
                nb.element == "N" && isSingleLike(b)
            }
            if (singleOs.size != 1 || singleNs.isNotEmpty()) continue

            val (ohAtom, ohBond) = singleOs.single()
            val oOtherHeavy = heavyOtherNeighbors(ohAtom.atomId, ohBond.bondId, adj)
            if (oOtherHeavy.isNotEmpty()) continue // Ester, not carboxylic acid

            val isCarboxylate = ohAtom.formalCharge < 0
            val isArylAcid = others.any { (nb, _) -> nb.element == "C" && nb.isAromatic }
            val isConj = hasAlphaBetaUnsaturation(k.carbon, adj)
            val subClass = buildList {
                if (isCarboxylate) add("Carboxylate")
                if (isArylAcid) add("Aromatic")
                if (isConj) add("α,β-Unsaturated")
            }.takeIf { it.isNotEmpty() }?.joinToString(", ")

            ctx.claimedCarbonylCarbonIds.add(k.carbon.atomId)
            ctx.claimedOxygenIds.addAll(listOf(k.oxygen.atomId, ohAtom.atomId))

            ctx.record(
                DetectedFunctionalGroup(
                    id = ctx.nextId("acid"),
                    type = FunctionalGroupType.CARBOXYLIC_ACID,
                    displayName = if (isCarboxylate) "Carboxylate" else "Carboxylic Acid",
                    coreAtomIds = setOf(k.carbon.atomId, k.oxygen.atomId, ohAtom.atomId),
                    anchorAtomId = k.carbon.atomId,
                    bondIds = setOf(k.coBond.bondId, ohBond.bondId),
                    subClass = subClass
                )
            )
        }
    }

    // 4. Carbamate (RO-C(=O)-NR'2), Urea (R2N-C(=O)-NR'2), Carbonate (RO-C(=O)-OR')
    private fun detectCarbamatesUreasCarbonates(
        molecule: PerceivedMolecule,
        adj: Map<Int, List<Pair<PerceivedAtom, PerceivedBond>>>,
        carbonyls: List<CarbonylCenter>,
        ctx: ClaimedAtomContext
    ) {
        for (k in carbonyls) {
            if (ctx.isCarbonylClaimed(k.carbon.atomId) || ctx.isOxygenClaimed(k.oxygen.atomId)) continue
            val others = heavyOtherNeighbors(k.carbon.atomId, k.coBond.bondId, adj)
            val singleOs = others.filter { (nb, b) ->
                nb.element == "O" && isSingleLike(b) && !ctx.isOxygenClaimed(nb.atomId)
            }
            val singleNs = others.filter { (nb, b) ->
                nb.element == "N" && isSingleLike(b) && !ctx.isNitrogenClaimed(nb.atomId)
            }

            when {
                singleOs.size == 1 && singleNs.size == 1 -> {
                    val (oAtom, oBond) = singleOs.single()
                    val (nAtom, nBond) = singleNs.single()
                    val isCyclic = k.carbon.ringIds.any { it in oAtom.ringIds && it in nAtom.ringIds }
                    ctx.claimedCarbonylCarbonIds.add(k.carbon.atomId)
                    ctx.claimedOxygenIds.addAll(listOf(k.oxygen.atomId, oAtom.atomId))
                    ctx.claimedNitrogenIds.add(nAtom.atomId)
                    ctx.record(
                        DetectedFunctionalGroup(
                            id = ctx.nextId("carbamate"),
                            type = FunctionalGroupType.CARBAMATE,
                            displayName = if (isCyclic) "Cyclic Carbamate" else "Carbamate",
                            coreAtomIds = setOf(k.carbon.atomId, k.oxygen.atomId, oAtom.atomId, nAtom.atomId),
                            anchorAtomId = k.carbon.atomId,
                            bondIds = setOf(k.coBond.bondId, oBond.bondId, nBond.bondId),
                            subClass = if (isCyclic) "Cyclic (Oxazolidinone)" else "Urethane / Protecting Group"
                        )
                    )
                }
                singleNs.size == 2 -> {
                    val (n1, b1) = singleNs[0]
                    val (n2, b2) = singleNs[1]
                    val isCyclic = k.carbon.ringIds.any { it in n1.ringIds && it in n2.ringIds }
                    ctx.claimedCarbonylCarbonIds.add(k.carbon.atomId)
                    ctx.claimedOxygenIds.add(k.oxygen.atomId)
                    ctx.claimedNitrogenIds.addAll(listOf(n1.atomId, n2.atomId))
                    ctx.record(
                        DetectedFunctionalGroup(
                            id = ctx.nextId("urea"),
                            type = FunctionalGroupType.UREA,
                            displayName = if (isCyclic) "Cyclic Urea" else "Urea",
                            coreAtomIds = setOf(k.carbon.atomId, k.oxygen.atomId, n1.atomId, n2.atomId),
                            anchorAtomId = k.carbon.atomId,
                            bondIds = setOf(k.coBond.bondId, b1.bondId, b2.bondId),
                            subClass = if (isCyclic) "Cyclic Urea" else "Acyclic"
                        )
                    )
                }
                singleOs.size == 2 -> {
                    val (o1, b1) = singleOs[0]
                    val (o2, b2) = singleOs[1]
                    val isCyclic = k.carbon.ringIds.any { it in o1.ringIds && it in o2.ringIds }
                    ctx.claimedCarbonylCarbonIds.add(k.carbon.atomId)
                    ctx.claimedOxygenIds.addAll(listOf(k.oxygen.atomId, o1.atomId, o2.atomId))
                    ctx.record(
                        DetectedFunctionalGroup(
                            id = ctx.nextId("carbonate"),
                            type = FunctionalGroupType.CARBONATE,
                            displayName = if (isCyclic) "Cyclic Carbonate" else "Carbonate",
                            coreAtomIds = setOf(k.carbon.atomId, k.oxygen.atomId, o1.atomId, o2.atomId),
                            anchorAtomId = k.carbon.atomId,
                            bondIds = setOf(k.coBond.bondId, b1.bondId, b2.bondId),
                            subClass = if (isCyclic) "Cyclic Carbonate" else "Acyclic"
                        )
                    )
                }
            }
        }
    }

    // 5. Ester & Lactone & Phenyl Ester: R-C(=O)-O-R'
    private fun detectEstersAndLactones(
        molecule: PerceivedMolecule,
        adj: Map<Int, List<Pair<PerceivedAtom, PerceivedBond>>>,
        carbonyls: List<CarbonylCenter>,
        ctx: ClaimedAtomContext
    ) {
        for (k in carbonyls) {
            if (ctx.isCarbonylClaimed(k.carbon.atomId) || ctx.isOxygenClaimed(k.oxygen.atomId)) continue
            val others = heavyOtherNeighbors(k.carbon.atomId, k.coBond.bondId, adj)
            val singleOs = others.filter { (nb, b) ->
                nb.element == "O" && isSingleLike(b) && !ctx.isOxygenClaimed(nb.atomId)
            }
            if (singleOs.size != 1) continue
            if (others.any { (nb, b) -> nb.element == "N" && isSingleLike(b) }) continue

            val (oAtom, oBond) = singleOs.single()
            val oOtherHeavy = heavyOtherNeighbors(oAtom.atomId, oBond.bondId, adj)
            if (oOtherHeavy.isEmpty()) continue

            val rPrime = oOtherHeavy.first().first
            val isCyclic = k.carbon.ringIds.any { it in oAtom.ringIds }
            val isPhenylEster = rPrime.element == "C" && rPrime.isAromatic
            val isConj = hasAlphaBetaUnsaturation(k.carbon, adj)

            val type = when {
                isCyclic -> FunctionalGroupType.LACTONE
                isPhenylEster -> FunctionalGroupType.PHENYL_ESTER
                else -> FunctionalGroupType.ESTER
            }

            val alkylPrefix = if (!isCyclic && !isPhenylEster && rPrime.element == "C" && rPrime.heavyNeighborCount == 1) {
                "Methyl Ester"
            } else if (!isCyclic && !isPhenylEster && rPrime.element == "C" && rPrime.heavyNeighborCount == 2 &&
                adj[rPrime.atomId].orEmpty().any { (n2, _) -> n2.atomId != oAtom.atomId && n2.element == "C" && n2.heavyNeighborCount == 1 }
            ) {
                "Ethyl Ester"
            } else {
                null
            }

            val displayName = alkylPrefix ?: type.defaultDisplayName
            val subClass = buildList {
                if (isCyclic) add("Cyclic (Lactone)")
                if (isPhenylEster) add("Aryl / Phenyl Ester")
                if (isConj) add("α,β-Unsaturated")
            }.takeIf { it.isNotEmpty() }?.joinToString(", ")

            ctx.claimedCarbonylCarbonIds.add(k.carbon.atomId)
            ctx.claimedOxygenIds.addAll(listOf(k.oxygen.atomId, oAtom.atomId))

            ctx.record(
                DetectedFunctionalGroup(
                    id = ctx.nextId("ester"),
                    type = type,
                    displayName = displayName,
                    coreAtomIds = setOf(k.carbon.atomId, k.oxygen.atomId, oAtom.atomId),
                    anchorAtomId = k.carbon.atomId,
                    bondIds = setOf(k.coBond.bondId, oBond.bondId),
                    subClass = subClass
                )
            )
        }
    }

    // 6. Imide, Lactam & Amide: claim carbonyl C=O + attached N so neither Ketone nor Amine double-counts
    private fun detectImidesLactamsAmides(
        molecule: PerceivedMolecule,
        adj: Map<Int, List<Pair<PerceivedAtom, PerceivedBond>>>,
        carbonyls: List<CarbonylCenter>,
        ctx: ClaimedAtomContext
    ) {
        val carbonylByCarbon = carbonyls.associateBy { it.carbon.atomId }

        // Imides first: R-C(=O)-N(R')-C(=O)-R''
        for (nAtom in molecule.atoms) {
            if (nAtom.element != "N" || ctx.isNitrogenClaimed(nAtom.atomId)) continue
            val attachedCarbonyls = adj[nAtom.atomId].orEmpty().mapNotNull { (nb, bond) ->
                if (!isSingleLike(bond)) return@mapNotNull null
                val k = carbonylByCarbon[nb.atomId] ?: return@mapNotNull null
                if (ctx.isCarbonylClaimed(k.carbon.atomId) || ctx.isOxygenClaimed(k.oxygen.atomId)) return@mapNotNull null
                k to bond
            }
            if (attachedCarbonyls.size >= 2) {
                val (k1, b1) = attachedCarbonyls[0]
                val (k2, b2) = attachedCarbonyls[1]
                val isCyclic = nAtom.ringIds.any { it in k1.carbon.ringIds && it in k2.carbon.ringIds }
                ctx.claimedNitrogenIds.add(nAtom.atomId)
                ctx.claimedCarbonylCarbonIds.addAll(listOf(k1.carbon.atomId, k2.carbon.atomId))
                ctx.claimedOxygenIds.addAll(listOf(k1.oxygen.atomId, k2.oxygen.atomId))
                ctx.record(
                    DetectedFunctionalGroup(
                        id = ctx.nextId("imide"),
                        type = FunctionalGroupType.IMIDE,
                        displayName = if (isCyclic) "Cyclic Imide" else "Imide",
                        coreAtomIds = setOf(k1.carbon.atomId, k1.oxygen.atomId, nAtom.atomId, k2.carbon.atomId, k2.oxygen.atomId),
                        anchorAtomId = nAtom.atomId,
                        bondIds = setOf(k1.coBond.bondId, b1.bondId, b2.bondId, k2.coBond.bondId),
                        subClass = if (isCyclic) "Cyclic Imide" else "Acyclic"
                    )
                )
            }
        }

        // Lactams & Amides
        for (k in carbonyls) {
            if (ctx.isCarbonylClaimed(k.carbon.atomId) || ctx.isOxygenClaimed(k.oxygen.atomId)) continue
            val others = heavyOtherNeighbors(k.carbon.atomId, k.coBond.bondId, adj)
            val nMatch = others.firstOrNull { (nb, b) ->
                nb.element == "N" && isSingleLike(b) && !ctx.isNitrogenClaimed(nb.atomId)
            } ?: continue
            val (nAtom, nBond) = nMatch
            val isCyclic = k.carbon.ringIds.any { it in nAtom.ringIds }
            val nCarbonCount = adj[nAtom.atomId].orEmpty().count { (nb, _) -> nb.element == "C" && nb.atomId != k.carbon.atomId }
            val deg = when (nCarbonCount) {
                0 -> "1°"
                1 -> "2°"
                else -> "3°"
            }

            ctx.claimedCarbonylCarbonIds.add(k.carbon.atomId)
            ctx.claimedOxygenIds.add(k.oxygen.atomId)
            ctx.claimedNitrogenIds.add(nAtom.atomId)

            val (type, display) = when {
                isCyclic -> FunctionalGroupType.LACTAM to "Lactam"
                nCarbonCount == 0 -> FunctionalGroupType.PRIMARY_AMIDE to "1° Amide"
                nCarbonCount == 1 -> FunctionalGroupType.SECONDARY_AMIDE to "2° Amide"
                else -> FunctionalGroupType.TERTIARY_AMIDE to "3° Amide"
            }
            ctx.record(
                DetectedFunctionalGroup(
                    id = ctx.nextId(if (isCyclic) "lactam" else "amide"),
                    type = type,
                    displayName = display,
                    coreAtomIds = setOf(k.carbon.atomId, k.oxygen.atomId, nAtom.atomId),
                    anchorAtomId = k.carbon.atomId,
                    bondIds = setOf(k.coBond.bondId, nBond.bondId),
                    subClass = if (isCyclic) "Cyclic (Lactam), ${k.carbon.smallestRingSize ?: ""}-ring".trimEnd(' ', ',') else deg
                )
            )
        }
    }

    // 7. Thioester: R-C(=O)-S-R'
    private fun detectThioesters(
        molecule: PerceivedMolecule,
        adj: Map<Int, List<Pair<PerceivedAtom, PerceivedBond>>>,
        carbonyls: List<CarbonylCenter>,
        ctx: ClaimedAtomContext
    ) {
        for (k in carbonyls) {
            if (ctx.isCarbonylClaimed(k.carbon.atomId) || ctx.isOxygenClaimed(k.oxygen.atomId)) continue
            val others = heavyOtherNeighbors(k.carbon.atomId, k.coBond.bondId, adj)
            val sMatch = others.firstOrNull { (nb, b) ->
                nb.element == "S" && isSingleLike(b) && !ctx.isSulfurClaimed(nb.atomId)
            } ?: continue
            val (sAtom, sBond) = sMatch
            ctx.claimedCarbonylCarbonIds.add(k.carbon.atomId)
            ctx.claimedOxygenIds.add(k.oxygen.atomId)
            ctx.claimedSulfurIds.add(sAtom.atomId)
            ctx.record(
                DetectedFunctionalGroup(
                    id = ctx.nextId("thioester"),
                    type = FunctionalGroupType.THIOESTER,
                    displayName = "Thioester",
                    coreAtomIds = setOf(k.carbon.atomId, k.oxygen.atomId, sAtom.atomId),
                    anchorAtomId = k.carbon.atomId,
                    bondIds = setOf(k.coBond.bondId, sBond.bondId),
                    subClass = null
                )
            )
        }
    }

    // 8. Aldehyde: R-CH=O
    private fun detectAldehydes(
        molecule: PerceivedMolecule,
        adj: Map<Int, List<Pair<PerceivedAtom, PerceivedBond>>>,
        carbonyls: List<CarbonylCenter>,
        ctx: ClaimedAtomContext
    ) {
        for (k in carbonyls) {
            if (ctx.isCarbonylClaimed(k.carbon.atomId) || ctx.isOxygenClaimed(k.oxygen.atomId)) continue
            val others = heavyOtherNeighbors(k.carbon.atomId, k.coBond.bondId, adj)
            if (others.size > 1) continue
            if (others.size == 1 && others.single().first.element != "C") continue

            val subClass = when {
                others.isEmpty() -> "Formaldehyde"
                others.single().first.isAromatic -> "Aromatic (Aryl Aldehyde)"
                hasAlphaBetaUnsaturation(k.carbon, adj) -> "α,β-Unsaturated"
                else -> "Aliphatic"
            }

            ctx.claimedCarbonylCarbonIds.add(k.carbon.atomId)
            ctx.claimedOxygenIds.add(k.oxygen.atomId)

            ctx.record(
                DetectedFunctionalGroup(
                    id = ctx.nextId("aldehyde"),
                    type = FunctionalGroupType.ALDEHYDE,
                    displayName = "Aldehyde",
                    coreAtomIds = setOf(k.carbon.atomId, k.oxygen.atomId),
                    anchorAtomId = k.carbon.atomId,
                    bondIds = setOf(k.coBond.bondId),
                    subClass = subClass
                )
            )
        }
    }

    // 9. Ketone: R-C(=O)-R'
    private fun detectKetones(
        molecule: PerceivedMolecule,
        adj: Map<Int, List<Pair<PerceivedAtom, PerceivedBond>>>,
        carbonyls: List<CarbonylCenter>,
        ctx: ClaimedAtomContext
    ) {
        val allCarbonylIds = carbonyls.map { it.carbon.atomId }.toSet()
        for (k in carbonyls) {
            if (ctx.isCarbonylClaimed(k.carbon.atomId) || ctx.isOxygenClaimed(k.oxygen.atomId)) continue
            val others = heavyOtherNeighbors(k.carbon.atomId, k.coBond.bondId, adj)
            if (others.size != 2 || others.any { it.first.element != "C" }) continue

            val cNeighbors = others.map { it.first }
            val arylCount = cNeighbors.count { it.isAromatic }
            val isCyclic = k.carbon.ringIds.isNotEmpty()
            val isAlphaDiketone = cNeighbors.any { it.atomId in allCarbonylIds }
            val isConj = hasAlphaBetaUnsaturation(k.carbon, adj)

            val tags = buildList {
                if (isCyclic) add("Cyclic Ketone")
                when (arylCount) {
                    2 -> add("Diaryl Ketone")
                    1 -> add("Aromatic (Aryl Ketone)")
                }
                if (isAlphaDiketone) add("α-Diketone")
                if (isConj) add("α,β-Unsaturated")
            }

            ctx.claimedCarbonylCarbonIds.add(k.carbon.atomId)
            ctx.claimedOxygenIds.add(k.oxygen.atomId)

            ctx.record(
                DetectedFunctionalGroup(
                    id = ctx.nextId("ketone"),
                    type = FunctionalGroupType.KETONE,
                    displayName = "Ketone",
                    coreAtomIds = setOf(k.carbon.atomId, k.oxygen.atomId),
                    anchorAtomId = k.carbon.atomId,
                    bondIds = setOf(k.coBond.bondId),
                    subClass = tags.takeIf { it.isNotEmpty() }?.joinToString(", ")
                )
            )
        }
    }

    // 10. Acetal / Ketal & Hemiacetal / Hemiketal: two unclaimed sp3 single-bonded oxygens on same C
    private fun detectAcetalsAndHemiacetals(
        molecule: PerceivedMolecule,
        adj: Map<Int, List<Pair<PerceivedAtom, PerceivedBond>>>,
        ctx: ClaimedAtomContext
    ) {
        for (cAtom in molecule.atoms) {
            if (cAtom.element != "C" || cAtom.isAromatic || cAtom.hybridization != Hybridization.SP3) continue
            if (ctx.isCarbonylClaimed(cAtom.atomId)) continue

            val singleOs = adj[cAtom.atomId].orEmpty().filter { (nb, b) ->
                nb.element == "O" &&
                    !nb.isAromatic &&
                    isSingleLike(b) &&
                    !ctx.isOxygenClaimed(nb.atomId) &&
                    // Ensure O is bonded only to C atoms (not peroxide O-O or silyl O-Si or nitro O-N)
                    heavyOtherNeighbors(nb.atomId, b.bondId, adj).all { it.first.element == "C" }
            }
            if (singleOs.size < 2) continue

            val (o1, b1) = singleOs[0]
            val (o2, b2) = singleOs[1]
            val o1HasR = heavyOtherNeighbors(o1.atomId, b1.bondId, adj).isNotEmpty()
            val o2HasR = heavyOtherNeighbors(o2.atomId, b2.bondId, adj).isNotEmpty()
            val cSubstituents = adj[cAtom.atomId].orEmpty().count { (nb, _) -> nb.element == "C" }
            val isCyclic = cAtom.ringIds.any { it in o1.ringIds && it in o2.ringIds }

            val (type, displayName) = when {
                o1HasR && o2HasR -> {
                    if (cSubstituents >= 2) {
                        FunctionalGroupType.KETAL to "Ketal"
                    } else {
                        FunctionalGroupType.ACETAL to "Acetal"
                    }
                }
                o1HasR != o2HasR -> {
                    if (cSubstituents >= 2) {
                        FunctionalGroupType.HEMIKETAL to "Hemiketal"
                    } else {
                        FunctionalGroupType.HEMIACETAL to "Hemiacetal"
                    }
                }
                else -> continue // gem-diol (hydrate): skip labeling as acetal/ketal
            }

            ctx.claimedSp3AcetalCarbonIds.add(cAtom.atomId)
            ctx.claimedOxygenIds.addAll(listOf(o1.atomId, o2.atomId))

            val subClass = buildList {
                if (isCyclic) add("Cyclic (e.g., Dioxolane/Dioxane)")
                add("Acid-Labile Protecting Group")
            }.joinToString(" • ")

            ctx.record(
                DetectedFunctionalGroup(
                    id = ctx.nextId(type.name.lowercase()),
                    type = type,
                    displayName = displayName,
                    coreAtomIds = setOf(cAtom.atomId, o1.atomId, o2.atomId),
                    anchorAtomId = cAtom.atomId,
                    bondIds = setOf(b1.bondId, b2.bondId),
                    subClass = subClass
                )
            )
        }
    }

    // 11. Epoxide (Oxirane): 3-membered C–O–C ring
    private fun detectEpoxides(
        molecule: PerceivedMolecule,
        adj: Map<Int, List<Pair<PerceivedAtom, PerceivedBond>>>,
        ctx: ClaimedAtomContext
    ) {
        for (ring in molecule.rings) {
            if (ring.size != 3) continue
            val ringAtoms = ring.atomIds.mapNotNull { molecule.atomById(it) }
            if (ringAtoms.size != 3) continue
            val oxygens = ringAtoms.filter { it.element == "O" && !ctx.isOxygenClaimed(it.atomId) }
            val carbons = ringAtoms.filter { it.element == "C" && !ctx.isCarbonylClaimed(it.atomId) }
            if (oxygens.size != 1 || carbons.size != 2) continue

            val oAtom = oxygens.single()
            ctx.claimedOxygenIds.add(oAtom.atomId)
            ctx.record(
                DetectedFunctionalGroup(
                    id = ctx.nextId("epoxide"),
                    type = FunctionalGroupType.EPOXIDE,
                    displayName = "Epoxide",
                    coreAtomIds = ring.atomIds.toSet(),
                    anchorAtomId = oAtom.atomId,
                    bondIds = ring.bondIds.toSet(),
                    subClass = "Oxirane (3-membered strained ring)"
                )
            )
        }
    }

    // 12. Peroxide / Hydroperoxide: R-O-O-R' / R-O-O-H
    private fun detectPeroxides(
        molecule: PerceivedMolecule,
        adj: Map<Int, List<Pair<PerceivedAtom, PerceivedBond>>>,
        ctx: ClaimedAtomContext
    ) {
        for (bond in molecule.bonds) {
            if (!isSingleLike(bond)) continue
            val a1 = molecule.atomById(bond.atom1Id) ?: continue
            val a2 = molecule.atomById(bond.atom2Id) ?: continue
            if (a1.element != "O" || a2.element != "O") continue
            if (ctx.isOxygenClaimed(a1.atomId) || ctx.isOxygenClaimed(a2.atomId)) continue

            val a1Other = heavyOtherNeighbors(a1.atomId, bond.bondId, adj)
            val a2Other = heavyOtherNeighbors(a2.atomId, bond.bondId, adj)
            val isHydroperoxide = a1Other.isEmpty() || a2Other.isEmpty()

            ctx.claimedOxygenIds.addAll(listOf(a1.atomId, a2.atomId))
            ctx.record(
                DetectedFunctionalGroup(
                    id = ctx.nextId("peroxide"),
                    type = if (isHydroperoxide) FunctionalGroupType.HYDROPEROXIDE else FunctionalGroupType.PEROXIDE,
                    displayName = if (isHydroperoxide) "Hydroperoxide" else "Peroxide",
                    coreAtomIds = setOf(a1.atomId, a2.atomId),
                    anchorAtomId = a1.atomId,
                    bondIds = setOf(bond.bondId),
                    subClass = if (isHydroperoxide) "R–O–OH" else "R–O–O–R'"
                )
            )
        }
    }

    // 13. Phenol: Ar-OH (only claims O so adjacent ring substituents & C-H positions stay free!)
    private fun detectPhenols(
        molecule: PerceivedMolecule,
        adj: Map<Int, List<Pair<PerceivedAtom, PerceivedBond>>>,
        ctx: ClaimedAtomContext
    ) {
        for (oAtom in molecule.atoms) {
            if (oAtom.element != "O" || oAtom.isAromatic || ctx.isOxygenClaimed(oAtom.atomId)) continue
            val heavy = adj[oAtom.atomId].orEmpty().filter { it.first.element != "H" }
            if (heavy.size != 1) continue
            val (cAtom, bond) = heavy.single()
            if (!isSingleLike(bond) || cAtom.element != "C" || !cAtom.isAromatic) continue

            ctx.claimedOxygenIds.add(oAtom.atomId)
            ctx.record(
                DetectedFunctionalGroup(
                    id = ctx.nextId("phenol"),
                    type = FunctionalGroupType.PHENOL,
                    displayName = "Phenol",
                    coreAtomIds = setOf(oAtom.atomId),
                    anchorAtomId = oAtom.atomId,
                    bondIds = setOf(bond.bondId),
                    subClass = if (oAtom.formalCharge < 0) "Phenoxide" else "Ar–OH"
                )
            )
        }
    }

    // 14. Enol: non-aromatic C=C-OH
    private fun detectEnols(
        molecule: PerceivedMolecule,
        adj: Map<Int, List<Pair<PerceivedAtom, PerceivedBond>>>,
        ctx: ClaimedAtomContext
    ) {
        for (oAtom in molecule.atoms) {
            if (oAtom.element != "O" || oAtom.isAromatic || ctx.isOxygenClaimed(oAtom.atomId)) continue
            val heavy = adj[oAtom.atomId].orEmpty().filter { it.first.element != "H" }
            if (heavy.size != 1) continue
            val (cAtom, bond) = heavy.single()
            if (!isSingleLike(bond) || cAtom.element != "C" || cAtom.isAromatic || ctx.isCarbonylClaimed(cAtom.atomId)) continue
            val hasDoubleCC = adj[cAtom.atomId].orEmpty().any { (_, b2) -> b2.isLocalizedAlkene }
            if (!hasDoubleCC) continue

            ctx.claimedOxygenIds.add(oAtom.atomId)
            ctx.record(
                DetectedFunctionalGroup(
                    id = ctx.nextId("enol"),
                    type = FunctionalGroupType.ENOL,
                    displayName = "Enol",
                    coreAtomIds = setOf(oAtom.atomId, cAtom.atomId),
                    anchorAtomId = oAtom.atomId,
                    bondIds = setOf(bond.bondId),
                    subClass = "C=C–OH"
                )
            )
        }
    }

    // 15. Alcohol: 1°, 2°, 3° (with Benzylic / Allylic contextual tagging)
    private fun detectAlcohols(
        molecule: PerceivedMolecule,
        adj: Map<Int, List<Pair<PerceivedAtom, PerceivedBond>>>,
        ctx: ClaimedAtomContext
    ) {
        for (oAtom in molecule.atoms) {
            if (oAtom.element != "O" || oAtom.isAromatic || ctx.isOxygenClaimed(oAtom.atomId)) continue
            val heavy = adj[oAtom.atomId].orEmpty().filter { it.first.element != "H" }
            if (heavy.size != 1) continue
            val (cAtom, bond) = heavy.single()
            if (!isSingleLike(bond) || cAtom.element != "C" || cAtom.isAromatic || ctx.isCarbonylClaimed(cAtom.atomId)) continue

            val carbonNeighbors = adj[cAtom.atomId].orEmpty()
                .map { it.first }
                .filter { it.element == "C" }
            val degree = carbonNeighbors.size
            val (type, degLabel) = when {
                degree >= 3 -> FunctionalGroupType.TERTIARY_ALCOHOL to "3° Alcohol"
                degree == 2 -> FunctionalGroupType.SECONDARY_ALCOHOL to "2° Alcohol"
                else -> FunctionalGroupType.PRIMARY_ALCOHOL to "1° Alcohol"
            }

            val isBenzylic = carbonNeighbors.any { it.isAromatic }
            val isAllylic = carbonNeighbors.any { nb ->
                adj[nb.atomId].orEmpty().any { (_, b2) -> b2.isLocalizedAlkene }
            }
            val tags = buildList {
                add(if (degree >= 3) "3°" else if (degree == 2) "2°" else "1°")
                if (isBenzylic) add("Benzylic")
                if (isAllylic) add("Allylic")
            }

            val displayName = when {
                isBenzylic && isAllylic -> "$degLabel (Benzylic, Allylic)"
                isBenzylic -> "$degLabel (Benzylic)"
                isAllylic -> "$degLabel (Allylic)"
                else -> degLabel
            }

            ctx.claimedOxygenIds.add(oAtom.atomId)
            ctx.record(
                DetectedFunctionalGroup(
                    id = ctx.nextId("alcohol"),
                    type = type,
                    displayName = displayName,
                    coreAtomIds = setOf(oAtom.atomId, cAtom.atomId),
                    anchorAtomId = oAtom.atomId,
                    bondIds = setOf(bond.bondId),
                    subClass = tags.joinToString(", ")
                )
            )
        }
    }

    // 16. Silyl Ether: R-O-SiR'3 (protecting group)
    private fun detectSilylEthers(
        molecule: PerceivedMolecule,
        adj: Map<Int, List<Pair<PerceivedAtom, PerceivedBond>>>,
        ctx: ClaimedAtomContext
    ) {
        for (oAtom in molecule.atoms) {
            if (oAtom.element != "O" || oAtom.isAromatic || ctx.isOxygenClaimed(oAtom.atomId)) continue
            val heavy = adj[oAtom.atomId].orEmpty().filter { it.first.element != "H" && isSingleLike(it.second) }
            if (heavy.isEmpty() || heavy.size > 2) continue
            if (heavy.none { it.first.element == "Si" }) continue
            if (heavy.any { it.first.element != "Si" && it.first.element != "C" }) continue

            ctx.claimedOxygenIds.add(oAtom.atomId)
            ctx.record(
                DetectedFunctionalGroup(
                    id = ctx.nextId("silyl_ether"),
                    type = FunctionalGroupType.SILYL_ETHER,
                    displayName = "Silyl Ether",
                    coreAtomIds = setOf(oAtom.atomId) + heavy.map { it.first.atomId },
                    anchorAtomId = oAtom.atomId,
                    bondIds = heavy.map { it.second.bondId }.toSet(),
                    subClass = "Protecting Group (R–O–SiR'₃)"
                )
            )
        }
    }

    // 17. Ether: Aryl Ether, Cyclic Ether, Vinyl Ether, Dialkyl Ether (excludes aromatic furan O!)
    private fun detectEthers(
        molecule: PerceivedMolecule,
        adj: Map<Int, List<Pair<PerceivedAtom, PerceivedBond>>>,
        ctx: ClaimedAtomContext
    ) {
        for (oAtom in molecule.atoms) {
            if (oAtom.element != "O" || oAtom.isAromatic || ctx.isOxygenClaimed(oAtom.atomId)) continue
            val heavy = adj[oAtom.atomId].orEmpty().filter { it.first.element != "H" }
            if (heavy.size != 2) continue
            if (!heavy.all { (nb, b) -> nb.element == "C" && isSingleLike(b) }) continue

            val (c1, b1) = heavy[0]
            val (c2, b2) = heavy[1]
            val hasAryl = c1.isAromatic || c2.isAromatic
            val isCyclic = oAtom.ringIds.isNotEmpty()
            val hasVinyl = !hasAryl && (
                adj[c1.atomId].orEmpty().any { (_, bb) -> bb.isLocalizedAlkene } ||
                    adj[c2.atomId].orEmpty().any { (_, bb) -> bb.isLocalizedAlkene }
                )

            val (type, displayName, subClass) = when {
                hasAryl -> Triple(FunctionalGroupType.ARYL_ETHER, "Aryl Ether", "Ar–OR")
                isCyclic -> Triple(FunctionalGroupType.CYCLIC_ETHER, "Cyclic Ether", "${oAtom.smallestRingSize ?: ""}-membered ring".trim())
                hasVinyl -> Triple(FunctionalGroupType.VINYL_ETHER, "Vinyl Ether", "C=C–OR")
                else -> Triple(FunctionalGroupType.DIALKYL_ETHER, "Ether", "R–O–R'")
            }

            ctx.claimedOxygenIds.add(oAtom.atomId)
            ctx.record(
                DetectedFunctionalGroup(
                    id = ctx.nextId("ether"),
                    type = type,
                    displayName = displayName,
                    coreAtomIds = setOf(oAtom.atomId),
                    anchorAtomId = oAtom.atomId,
                    bondIds = setOf(b1.bondId, b2.bondId),
                    subClass = subClass
                )
            )
        }
    }
}
