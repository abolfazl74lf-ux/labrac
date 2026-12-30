package com.example.ui.calculators.synthesisexplorer

/**
 * Part 2 of LabRAC's Exhaustive Functional Group Detector:
 * Strict hierarchical detection of Nitrogen, Sulfur, Boron, Halogen,
 * non-aromatic π-system (Alkyne / Alkene), and Aromatic/Heterocyclic Ring systems.
 *
 * Coordinated through [ClaimedAtomContext] with [OxygenCarbonylDetector] so
 * zero functional groups are double-counted or misclassified.
 */
object NitrogenSulfurHalidePiDetector {

    private val HALOGENS = setOf("F", "Cl", "Br", "I")

    fun detect(
        molecule: PerceivedMolecule,
        context: ClaimedAtomContext = ClaimedAtomContext()
    ): List<DetectedFunctionalGroup> {
        val adj = buildAdjacency(molecule)

        // Strict priority order — Sulfonamide MUST precede Amine & Sulfone!
        detectSulfonamidesAndSulfonates(molecule, adj, context)
        detectNitro(molecule, adj, context)
        detectAzidesAndDiazonium(molecule, adj, context)
        detectNitriles(molecule, adj, context)
        detectOximesHydrazonesImines(molecule, adj, context)
        detectAnilinesAndAmines(molecule, adj, context)

        // Remaining Sulfur & Boron groups
        detectSulfonesAndSulfoxides(molecule, adj, context)
        detectDisulfidesThiolsThioethers(molecule, adj, context)
        detectBoronGroups(molecule, adj, context)

        // Halogens (exact electronic & steric classification)
        detectHalogens(molecule, adj, context)

        // Non-aromatic π-systems (Alkynes & Alkenes)
        detectAlkynes(molecule, adj, context)
        detectAlkenes(molecule, adj, context)

        return context.detectedGroups.toList()
    }

    fun detectRingSystems(molecule: PerceivedMolecule): List<DetectedRingSystem> {
        val aromRings = molecule.aromaticRings
        if (aromRings.isEmpty()) return emptyList()

        val claimedRingIds = mutableSetOf<Int>()
        val results = mutableListOf<DetectedRingSystem>()
        var counter = 1
        fun nextId(prefix: String): String = "${prefix}_${counter++}"

        // 1. Detect fused bicyclic aromatic pairs first (Naphthalene, Indole)
        for (i in aromRings.indices) {
            val r1 = aromRings[i]
            if (r1.id in claimedRingIds) continue
            for (j in i + 1 until aromRings.size) {
                val r2 = aromRings[j]
                if (r2.id in claimedRingIds) continue
                val sharedAtoms = r1.atomIds.intersect(r2.atomIds.toSet())
                if (sharedAtoms.size < 2) continue

                val combinedAtoms = (r1.atomIds + r2.atomIds).toSet()
                val combinedBonds = (r1.bondIds + r2.bondIds).toSet()
                val elCounts = combinedAtoms.mapNotNull { molecule.atomById(it)?.element }
                    .groupingBy { it }.eachCount()

                when {
                    r1.size == 6 && r2.size == 6 && elCounts.keys == setOf("C") -> {
                        claimedRingIds.add(r1.id)
                        claimedRingIds.add(r2.id)
                        results.add(
                            DetectedRingSystem(
                                id = nextId("naphthalene"),
                                type = RingSystemType.NAPHTHALENE_FUSED,
                                displayName = RingSystemType.NAPHTHALENE_FUSED.displayName,
                                atomIds = combinedAtoms,
                                bondIds = combinedBonds,
                                ringIds = setOf(r1.id, r2.id),
                                electronicCharacter = RingSystemType.NAPHTHALENE_FUSED.electronicCharacter
                            )
                        )
                        break
                    }
                    ((r1.size == 6 && r2.size == 5) || (r1.size == 5 && r2.size == 6)) &&
                        elCounts.keys == setOf("C", "N") && elCounts["N"] == 1 -> {
                        claimedRingIds.add(r1.id)
                        claimedRingIds.add(r2.id)
                        results.add(
                            DetectedRingSystem(
                                id = nextId("indole"),
                                type = RingSystemType.INDOLE_RING,
                                displayName = RingSystemType.INDOLE_RING.displayName,
                                atomIds = combinedAtoms,
                                bondIds = combinedBonds,
                                ringIds = setOf(r1.id, r2.id),
                                electronicCharacter = RingSystemType.INDOLE_RING.electronicCharacter
                            )
                        )
                        break
                    }
                }
            }
        }

        // 2. Remaining monocyclic / ungrouped aromatic rings
        for (ring in aromRings) {
            if (ring.id in claimedRingIds) continue
            val elCounts = ring.atomIds.mapNotNull { molecule.atomById(it)?.element }
                .groupingBy { it }.eachCount()
            val ringType = when {
                ring.size == 6 && elCounts.keys == setOf("C") -> RingSystemType.BENZENE_RING
                ring.size == 6 && elCounts["N"] == 1 && elCounts["C"] == 5 -> RingSystemType.PYRIDINE_RING
                ring.size == 5 && elCounts["N"] == 1 && elCounts["C"] == 4 -> RingSystemType.PYRROLE_RING
                ring.size == 5 && elCounts["O"] == 1 && elCounts["C"] == 4 -> RingSystemType.FURAN_RING
                ring.size == 5 && elCounts["S"] == 1 && elCounts["C"] == 4 -> RingSystemType.THIOPHENE_RING
                else -> RingSystemType.OTHER_AROMATIC_RING
            }
            claimedRingIds.add(ring.id)
            results.add(
                DetectedRingSystem(
                    id = nextId(ringType.name.lowercase()),
                    type = ringType,
                    displayName = ringType.displayName,
                    atomIds = ring.atomIds.toSet(),
                    bondIds = ring.bondIds.toSet(),
                    ringIds = setOf(ring.id),
                    electronicCharacter = ringType.electronicCharacter
                )
            )
        }

        return results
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

    private fun isSingleLike(bond: PerceivedBond): Boolean =
        !bond.isAromatic && (
            bond.rawOrder == SynthesisBondOrder.SINGLE ||
                bond.rawOrder == SynthesisBondOrder.WEDGE_UP ||
                bond.rawOrder == SynthesisBondOrder.WEDGE_DOWN
            )

    // --- 1. Sulfonamide, Sulfonic Acid & Sulfonate Ester (before Amine & Sulfone!) ---
    private fun detectSulfonamidesAndSulfonates(
        molecule: PerceivedMolecule,
        adj: Map<Int, List<Pair<PerceivedAtom, PerceivedBond>>>,
        ctx: ClaimedAtomContext
    ) {
        for (sAtom in molecule.atoms) {
            if (sAtom.element != "S" || sAtom.isAromatic || ctx.isSulfurClaimed(sAtom.atomId)) continue
            val incident = adj[sAtom.atomId].orEmpty()
            val doubleOs = incident.filter { (nb, b) -> nb.element == "O" && b.rawOrder == SynthesisBondOrder.DOUBLE }
            if (doubleOs.size != 2) continue

            val singleNs = incident.filter { (nb, b) -> nb.element == "N" && isSingleLike(b) && !ctx.isNitrogenClaimed(nb.atomId) }
            val singleOs = incident.filter { (nb, b) -> nb.element == "O" && isSingleLike(b) && !ctx.isOxygenClaimed(nb.atomId) }

            when {
                singleNs.isNotEmpty() -> {
                    val (nAtom, nBond) = singleNs.first()
                    val coreAtoms = mutableSetOf(sAtom.atomId, nAtom.atomId)
                    val bondIds = mutableSetOf(nBond.bondId)
                    doubleOs.forEach { (o, b) ->
                        coreAtoms.add(o.atomId)
                        bondIds.add(b.bondId)
                        ctx.claimedOxygenIds.add(o.atomId)
                    }
                    ctx.claimedSulfurIds.add(sAtom.atomId)
                    ctx.claimedNitrogenIds.add(nAtom.atomId)
                    ctx.record(
                        DetectedFunctionalGroup(
                            id = ctx.nextId("sulfonamide"),
                            type = FunctionalGroupType.SULFONAMIDE,
                            displayName = "Sulfonamide",
                            coreAtomIds = coreAtoms,
                            anchorAtomId = sAtom.atomId,
                            bondIds = bondIds,
                            subClass = "R–SO₂–NR'₂"
                        )
                    )
                }
                singleOs.isNotEmpty() -> {
                    val (oSingle, oBond) = singleOs.first()
                    val oOtherHeavy = adj[oSingle.atomId].orEmpty()
                        .filter { (nb, b) -> b.bondId != oBond.bondId && nb.element != "H" }
                    val isEster = oOtherHeavy.isNotEmpty()
                    val coreAtoms = mutableSetOf(sAtom.atomId, oSingle.atomId)
                    val bondIds = mutableSetOf(oBond.bondId)
                    doubleOs.forEach { (o, b) ->
                        coreAtoms.add(o.atomId)
                        bondIds.add(b.bondId)
                        ctx.claimedOxygenIds.add(o.atomId)
                    }
                    ctx.claimedSulfurIds.add(sAtom.atomId)
                    ctx.claimedOxygenIds.add(oSingle.atomId)

                    val isArylSulfonyl = incident.any { (nb, _) -> nb.element == "C" && nb.isAromatic }
                    val type = if (isEster) FunctionalGroupType.SULFONATE_ESTER else FunctionalGroupType.SULFONIC_ACID
                    val display = if (isEster) "Sulfonate Ester" else "Sulfonic Acid"
                    val sub = if (isEster) {
                        if (isArylSulfonyl) "Tosylate / Aryl Sulfonate (Leaving Group)" else "Mesylate / Alkyl Sulfonate (Leaving Group)"
                    } else {
                        "Strong Organic Acid (–SO₃H)"
                    }
                    ctx.record(
                        DetectedFunctionalGroup(
                            id = ctx.nextId(if (isEster) "sulfonate" else "sulfonic_acid"),
                            type = type,
                            displayName = display,
                            coreAtomIds = coreAtoms,
                            anchorAtomId = sAtom.atomId,
                            bondIds = bondIds,
                            subClass = sub
                        )
                    )
                }
            }
        }
    }

    // --- 2. Nitro (supports BOTH N(=O)=O and [N+](=O)[O-]) ---
    private fun detectNitro(
        molecule: PerceivedMolecule,
        adj: Map<Int, List<Pair<PerceivedAtom, PerceivedBond>>>,
        ctx: ClaimedAtomContext
    ) {
        for (nAtom in molecule.atoms) {
            if (nAtom.element != "N" || nAtom.isAromatic || ctx.isNitrogenClaimed(nAtom.atomId)) continue
            val incident = adj[nAtom.atomId].orEmpty()
            val oxyNeighbors = incident.filter { (nb, _) -> nb.element == "O" && !ctx.isOxygenClaimed(nb.atomId) }
            if (oxyNeighbors.size != 2) continue

            val twoDoubles = oxyNeighbors.count { it.second.rawOrder == SynthesisBondOrder.DOUBLE } == 2
            val dipolar = nAtom.formalCharge >= 1 && oxyNeighbors.any { it.second.rawOrder == SynthesisBondOrder.DOUBLE }
            if (!twoDoubles && !dipolar) continue

            val attachedC = incident.firstOrNull { (nb, _) -> nb.element == "C" }?.first
            val subClass = if (attachedC?.isAromatic == true) "Aromatic Nitro" else "Aliphatic Nitro"

            ctx.claimedNitrogenIds.add(nAtom.atomId)
            val coreAtoms = mutableSetOf(nAtom.atomId)
            val bondIds = mutableSetOf<Int>()
            oxyNeighbors.forEach { (o, b) ->
                ctx.claimedOxygenIds.add(o.atomId)
                coreAtoms.add(o.atomId)
                bondIds.add(b.bondId)
            }
            ctx.record(
                DetectedFunctionalGroup(
                    id = ctx.nextId("nitro"),
                    type = FunctionalGroupType.NITRO,
                    displayName = "Nitro",
                    coreAtomIds = coreAtoms,
                    anchorAtomId = nAtom.atomId,
                    bondIds = bondIds,
                    subClass = subClass
                )
            )
        }
    }

    // --- 3. Azide (R-N=N=N / R-N-N≡N) & Diazonium (Ar-N≡N+) ---
    private fun detectAzidesAndDiazonium(
        molecule: PerceivedMolecule,
        adj: Map<Int, List<Pair<PerceivedAtom, PerceivedBond>>>,
        ctx: ClaimedAtomContext
    ) {
        // Azides
        for (nCenter in molecule.atoms) {
            if (nCenter.element != "N" || nCenter.isAromatic || ctx.isNitrogenClaimed(nCenter.atomId)) continue
            val nNeighbors = adj[nCenter.atomId].orEmpty()
                .filter { (nb, _) -> nb.element == "N" && !ctx.isNitrogenClaimed(nb.atomId) }
            if (nNeighbors.size == 2) {
                val (n1, b1) = nNeighbors[0]
                val (n2, b2) = nNeighbors[1]
                val hasUnsaturation = b1.rawOrder == SynthesisBondOrder.DOUBLE ||
                    b2.rawOrder == SynthesisBondOrder.DOUBLE ||
                    b1.rawOrder == SynthesisBondOrder.TRIPLE ||
                    b2.rawOrder == SynthesisBondOrder.TRIPLE
                if (hasUnsaturation) {
                    ctx.claimedNitrogenIds.addAll(listOf(nCenter.atomId, n1.atomId, n2.atomId))
                    ctx.record(
                        DetectedFunctionalGroup(
                            id = ctx.nextId("azide"),
                            type = FunctionalGroupType.AZIDE,
                            displayName = "Azide",
                            coreAtomIds = setOf(nCenter.atomId, n1.atomId, n2.atomId),
                            anchorAtomId = nCenter.atomId,
                            bondIds = setOf(b1.bondId, b2.bondId),
                            subClass = "R–N₃ (Click / Reduction Partner)"
                        )
                    )
                }
            }
        }

        // Diazonium: Ar-N≡N+
        for (bond in molecule.bonds) {
            if (bond.rawOrder != SynthesisBondOrder.TRIPLE) continue
            val a1 = molecule.atomById(bond.atom1Id) ?: continue
            val a2 = molecule.atomById(bond.atom2Id) ?: continue
            if (a1.element != "N" || a2.element != "N") continue
            if (ctx.isNitrogenClaimed(a1.atomId) || ctx.isNitrogenClaimed(a2.atomId)) continue

            val isAryl = (adj[a1.atomId].orEmpty() + adj[a2.atomId].orEmpty())
                .any { (nb, _) -> nb.element == "C" && nb.isAromatic }
            ctx.claimedNitrogenIds.addAll(listOf(a1.atomId, a2.atomId))
            ctx.record(
                DetectedFunctionalGroup(
                    id = ctx.nextId("diazonium"),
                    type = FunctionalGroupType.DIAZONIUM,
                    displayName = "Diazonium",
                    coreAtomIds = setOf(a1.atomId, a2.atomId),
                    anchorAtomId = a1.atomId,
                    bondIds = setOf(bond.bondId),
                    subClass = if (isAryl) "Aryl Diazonium (Ar–N₂⁺)" else "Diazonium (–N₂⁺)"
                )
            )
        }
    }

    // --- 4. Nitrile (R-C≡N) ---
    private fun detectNitriles(
        molecule: PerceivedMolecule,
        adj: Map<Int, List<Pair<PerceivedAtom, PerceivedBond>>>,
        ctx: ClaimedAtomContext
    ) {
        for (bond in molecule.bonds) {
            if (bond.rawOrder != SynthesisBondOrder.TRIPLE) continue
            val a1 = molecule.atomById(bond.atom1Id) ?: continue
            val a2 = molecule.atomById(bond.atom2Id) ?: continue
            val (cAtom, nAtom) = when {
                a1.element == "C" && a2.element == "N" -> a1 to a2
                a2.element == "C" && a1.element == "N" -> a2 to a1
                else -> continue
            }
            if (ctx.isNitrogenClaimed(nAtom.atomId)) continue
            val isAryl = adj[cAtom.atomId].orEmpty().any { (nb, _) -> nb.element == "C" && nb.isAromatic }
            ctx.claimedNitrogenIds.add(nAtom.atomId)
            ctx.record(
                DetectedFunctionalGroup(
                    id = ctx.nextId("nitrile"),
                    type = FunctionalGroupType.NITRILE,
                    displayName = "Nitrile",
                    coreAtomIds = setOf(cAtom.atomId, nAtom.atomId),
                    anchorAtomId = cAtom.atomId,
                    bondIds = setOf(bond.bondId),
                    subClass = if (isAryl) "Aryl Nitrile" else "Aliphatic Nitrile"
                )
            )
        }
    }

    // --- 5. Oxime (C=N-OH), Hydrazone (C=N-NR2), Imine / Schiff Base (C=N-R) ---
    private fun detectOximesHydrazonesImines(
        molecule: PerceivedMolecule,
        adj: Map<Int, List<Pair<PerceivedAtom, PerceivedBond>>>,
        ctx: ClaimedAtomContext
    ) {
        for (bond in molecule.bonds) {
            if (bond.isAromatic || bond.rawOrder != SynthesisBondOrder.DOUBLE) continue
            val a1 = molecule.atomById(bond.atom1Id) ?: continue
            val a2 = molecule.atomById(bond.atom2Id) ?: continue
            val (cAtom, nAtom) = when {
                a1.element == "C" && a2.element == "N" -> a1 to a2
                a2.element == "C" && a1.element == "N" -> a2 to a1
                else -> continue
            }
            if (cAtom.isAromatic || nAtom.isAromatic || ctx.isNitrogenClaimed(nAtom.atomId)) continue

            val nOthers = adj[nAtom.atomId].orEmpty()
                .filter { (nb, b) -> b.bondId != bond.bondId && nb.element != "H" }
            val ohPartner = nOthers.firstOrNull { (nb, b) -> nb.element == "O" && isSingleLike(b) && !ctx.isOxygenClaimed(nb.atomId) }
            val nPartner = nOthers.firstOrNull { (nb, b) -> nb.element == "N" && isSingleLike(b) && !ctx.isNitrogenClaimed(nb.atomId) }

            when {
                ohPartner != null -> {
                    ctx.claimedNitrogenIds.add(nAtom.atomId)
                    ctx.claimedOxygenIds.add(ohPartner.first.atomId)
                    ctx.record(
                        DetectedFunctionalGroup(
                            id = ctx.nextId("oxime"),
                            type = FunctionalGroupType.OXIME,
                            displayName = "Oxime",
                            coreAtomIds = setOf(cAtom.atomId, nAtom.atomId, ohPartner.first.atomId),
                            anchorAtomId = nAtom.atomId,
                            bondIds = setOf(bond.bondId, ohPartner.second.bondId),
                            subClass = "C=N–OH"
                        )
                    )
                }
                nPartner != null -> {
                    ctx.claimedNitrogenIds.addAll(listOf(nAtom.atomId, nPartner.first.atomId))
                    ctx.record(
                        DetectedFunctionalGroup(
                            id = ctx.nextId("hydrazone"),
                            type = FunctionalGroupType.HYDRAZONE,
                            displayName = "Hydrazone",
                            coreAtomIds = setOf(cAtom.atomId, nAtom.atomId, nPartner.first.atomId),
                            anchorAtomId = nAtom.atomId,
                            bondIds = setOf(bond.bondId, nPartner.second.bondId),
                            subClass = "C=N–NR₂"
                        )
                    )
                }
                else -> {
                    ctx.claimedNitrogenIds.add(nAtom.atomId)
                    ctx.record(
                        DetectedFunctionalGroup(
                            id = ctx.nextId("imine"),
                            type = FunctionalGroupType.IMINE,
                            displayName = "Imine",
                            coreAtomIds = setOf(cAtom.atomId, nAtom.atomId),
                            anchorAtomId = nAtom.atomId,
                            bondIds = setOf(bond.bondId),
                            subClass = "Schiff Base (C=N–R)"
                        )
                    )
                }
            }
        }
    }

    // --- 6. Aniline (Ar-NR2) & Aliphatic Amine (1°, 2°, 3°, Quaternary Ammonium) ---
    private fun detectAnilinesAndAmines(
        molecule: PerceivedMolecule,
        adj: Map<Int, List<Pair<PerceivedAtom, PerceivedBond>>>,
        ctx: ClaimedAtomContext
    ) {
        for (nAtom in molecule.atoms) {
            if (nAtom.element != "N" || nAtom.isAromatic || ctx.isNitrogenClaimed(nAtom.atomId)) continue
            val heavy = adj[nAtom.atomId].orEmpty().filter { it.first.element != "H" }
            if (heavy.isEmpty() || !heavy.all { (nb, b) -> nb.element == "C" && isSingleLike(b) }) continue

            val arylNeighbors = heavy.count { (nb, _) -> nb.isAromatic }
            val cCount = heavy.size
            val deg = when {
                cCount >= 4 -> "4°"
                cCount == 3 -> "3°"
                cCount == 2 -> "2°"
                else -> "1°"
            }

            ctx.claimedNitrogenIds.add(nAtom.atomId)
            val bondIds = heavy.map { it.second.bondId }.toSet()

            if (cCount >= 4 || nAtom.formalCharge > 0 && cCount >= 4) {
                ctx.record(
                    DetectedFunctionalGroup(
                        id = ctx.nextId("ammonium"),
                        type = FunctionalGroupType.QUATERNARY_AMMONIUM,
                        displayName = "Quaternary Ammonium",
                        coreAtomIds = setOf(nAtom.atomId),
                        anchorAtomId = nAtom.atomId,
                        bondIds = bondIds,
                        subClass = "R₄N⁺"
                    )
                )
            } else if (arylNeighbors >= 1) {
                ctx.record(
                    DetectedFunctionalGroup(
                        id = ctx.nextId("aniline"),
                        type = FunctionalGroupType.ANILINE,
                        displayName = "Aniline",
                        coreAtomIds = setOf(nAtom.atomId),
                        anchorAtomId = nAtom.atomId,
                        bondIds = bondIds,
                        subClass = "$deg Aryl Amine"
                    )
                )
            } else {
                val (type, label) = when (cCount) {
                    1 -> FunctionalGroupType.PRIMARY_AMINE to "1° Amine"
                    2 -> FunctionalGroupType.SECONDARY_AMINE to "2° Amine"
                    else -> FunctionalGroupType.TERTIARY_AMINE to "3° Amine"
                }
                val isCyclic = nAtom.ringIds.isNotEmpty()
                ctx.record(
                    DetectedFunctionalGroup(
                        id = ctx.nextId("amine"),
                        type = type,
                        displayName = label,
                        coreAtomIds = setOf(nAtom.atomId),
                        anchorAtomId = nAtom.atomId,
                        bondIds = bondIds,
                        subClass = if (isCyclic) "$deg Cyclic Amine" else deg
                    )
                )
            }
        }
    }

    // --- 7. Sulfone & Sulfoxide ---
    private fun detectSulfonesAndSulfoxides(
        molecule: PerceivedMolecule,
        adj: Map<Int, List<Pair<PerceivedAtom, PerceivedBond>>>,
        ctx: ClaimedAtomContext
    ) {
        for (sAtom in molecule.atoms) {
            if (sAtom.element != "S" || sAtom.isAromatic || ctx.isSulfurClaimed(sAtom.atomId)) continue
            val incident = adj[sAtom.atomId].orEmpty()
            val doubleOs = incident.filter { (nb, b) -> nb.element == "O" && b.rawOrder == SynthesisBondOrder.DOUBLE }
            if (doubleOs.size == 2) {
                ctx.claimedSulfurIds.add(sAtom.atomId)
                doubleOs.forEach { ctx.claimedOxygenIds.add(it.first.atomId) }
                ctx.record(
                    DetectedFunctionalGroup(
                        id = ctx.nextId("sulfone"),
                        type = FunctionalGroupType.SULFONE,
                        displayName = "Sulfone",
                        coreAtomIds = setOf(sAtom.atomId) + doubleOs.map { it.first.atomId },
                        anchorAtomId = sAtom.atomId,
                        bondIds = doubleOs.map { it.second.bondId }.toSet(),
                        subClass = "R–SO₂–R'"
                    )
                )
            } else if (doubleOs.size == 1) {
                ctx.claimedSulfurIds.add(sAtom.atomId)
                ctx.claimedOxygenIds.add(doubleOs.single().first.atomId)
                ctx.record(
                    DetectedFunctionalGroup(
                        id = ctx.nextId("sulfoxide"),
                        type = FunctionalGroupType.SULFOXIDE,
                        displayName = "Sulfoxide",
                        coreAtomIds = setOf(sAtom.atomId, doubleOs.single().first.atomId),
                        anchorAtomId = sAtom.atomId,
                        bondIds = setOf(doubleOs.single().second.bondId),
                        subClass = "R–S(=O)–R'"
                    )
                )
            }
        }
    }

    // --- 8. Disulfide, Thiol & Thioether ---
    private fun detectDisulfidesThiolsThioethers(
        molecule: PerceivedMolecule,
        adj: Map<Int, List<Pair<PerceivedAtom, PerceivedBond>>>,
        ctx: ClaimedAtomContext
    ) {
        for (bond in molecule.bonds) {
            if (!isSingleLike(bond)) continue
            val a1 = molecule.atomById(bond.atom1Id) ?: continue
            val a2 = molecule.atomById(bond.atom2Id) ?: continue
            if (a1.element == "S" && a2.element == "S" &&
                !a1.isAromatic && !a2.isAromatic &&
                !ctx.isSulfurClaimed(a1.atomId) && !ctx.isSulfurClaimed(a2.atomId)
            ) {
                ctx.claimedSulfurIds.addAll(listOf(a1.atomId, a2.atomId))
                ctx.record(
                    DetectedFunctionalGroup(
                        id = ctx.nextId("disulfide"),
                        type = FunctionalGroupType.DISULFIDE,
                        displayName = "Disulfide",
                        coreAtomIds = setOf(a1.atomId, a2.atomId),
                        anchorAtomId = a1.atomId,
                        bondIds = setOf(bond.bondId),
                        subClass = "R–S–S–R'"
                    )
                )
            }
        }

        for (sAtom in molecule.atoms) {
            if (sAtom.element != "S" || sAtom.isAromatic || ctx.isSulfurClaimed(sAtom.atomId)) continue
            val heavy = adj[sAtom.atomId].orEmpty().filter { it.first.element != "H" && isSingleLike(it.second) }
            if (heavy.size == 1 && heavy.single().first.element == "C") {
                ctx.claimedSulfurIds.add(sAtom.atomId)
                ctx.record(
                    DetectedFunctionalGroup(
                        id = ctx.nextId("thiol"),
                        type = FunctionalGroupType.THIOL,
                        displayName = "Thiol",
                        coreAtomIds = setOf(sAtom.atomId),
                        anchorAtomId = sAtom.atomId,
                        bondIds = setOf(heavy.single().second.bondId),
                        subClass = "R–SH"
                    )
                )
            } else if (heavy.size == 2 && heavy.all { it.first.element == "C" }) {
                ctx.claimedSulfurIds.add(sAtom.atomId)
                ctx.record(
                    DetectedFunctionalGroup(
                        id = ctx.nextId("thioether"),
                        type = FunctionalGroupType.THIOETHER,
                        displayName = "Thioether",
                        coreAtomIds = setOf(sAtom.atomId),
                        anchorAtomId = sAtom.atomId,
                        bondIds = heavy.map { it.second.bondId }.toSet(),
                        subClass = "Sulfide (R–S–R')"
                    )
                )
            }
        }
    }

    // --- 9. Boronic Acid & Boronate Ester ---
    private fun detectBoronGroups(
        molecule: PerceivedMolecule,
        adj: Map<Int, List<Pair<PerceivedAtom, PerceivedBond>>>,
        ctx: ClaimedAtomContext
    ) {
        for (bAtom in molecule.atoms) {
            if (bAtom.element != "B" || ctx.isBoronClaimed(bAtom.atomId)) continue
            val oxyNeighbors = adj[bAtom.atomId].orEmpty()
                .filter { (nb, b) -> nb.element == "O" && isSingleLike(b) && !ctx.isOxygenClaimed(nb.atomId) }
            if (oxyNeighbors.size < 2) continue

            val esterCount = oxyNeighbors.count { (o, b) ->
                adj[o.atomId].orEmpty().any { (n2, b2) -> b2.bondId != b.bondId && n2.element != "H" }
            }
            val isEster = esterCount >= 1
            ctx.claimedBoronIds.add(bAtom.atomId)
            oxyNeighbors.forEach { ctx.claimedOxygenIds.add(it.first.atomId) }

            ctx.record(
                DetectedFunctionalGroup(
                    id = ctx.nextId(if (isEster) "boronate" else "boronic_acid"),
                    type = if (isEster) FunctionalGroupType.BORONATE_ESTER else FunctionalGroupType.BORONIC_ACID,
                    displayName = if (isEster) "Boronate Ester" else "Boronic Acid",
                    coreAtomIds = setOf(bAtom.atomId) + oxyNeighbors.map { it.first.atomId },
                    anchorAtomId = bAtom.atomId,
                    bondIds = oxyNeighbors.map { it.second.bondId }.toSet(),
                    subClass = "Suzuki–Miyaura Coupling Partner"
                )
            )
        }
    }

    // --- 10. Halogens (exact electronic & steric classification) ---
    private fun detectHalogens(
        molecule: PerceivedMolecule,
        adj: Map<Int, List<Pair<PerceivedAtom, PerceivedBond>>>,
        ctx: ClaimedAtomContext
    ) {
        for (hal in molecule.atoms) {
            if (hal.element !in HALOGENS || ctx.isHalogenClaimed(hal.atomId)) continue
            val heavy = adj[hal.atomId].orEmpty().filter { it.first.element != "H" }
            if (heavy.size != 1) continue
            val (cAtom, bond) = heavy.single()
            if (cAtom.element != "C" || !isSingleLike(bond)) continue

            ctx.claimedHalogenIds.add(hal.atomId)

            val isVinyl = !cAtom.isAromatic && adj[cAtom.atomId].orEmpty().any { (_, b2) -> b2.isLocalizedAlkene }
            when {
                cAtom.isAromatic -> {
                    ctx.record(
                        DetectedFunctionalGroup(
                            id = ctx.nextId("aryl_halide"),
                            type = FunctionalGroupType.ARYL_HALIDE,
                            displayName = "Aryl Halide (${hal.element})",
                            coreAtomIds = setOf(hal.atomId, cAtom.atomId),
                            anchorAtomId = hal.atomId,
                            bondIds = setOf(bond.bondId),
                            subClass = "Ar–${hal.element}"
                        )
                    )
                }
                isVinyl -> {
                    ctx.record(
                        DetectedFunctionalGroup(
                            id = ctx.nextId("vinyl_halide"),
                            type = FunctionalGroupType.VINYL_HALIDE,
                            displayName = "Vinyl Halide (${hal.element})",
                            coreAtomIds = setOf(hal.atomId, cAtom.atomId),
                            anchorAtomId = hal.atomId,
                            bondIds = setOf(bond.bondId),
                            subClass = "C=C–${hal.element}"
                        )
                    )
                }
                else -> {
                    val carbonNeighbors = adj[cAtom.atomId].orEmpty()
                        .map { it.first }
                        .filter { it.element == "C" }
                    val degLabel = when (carbonNeighbors.size) {
                        0 -> "Methyl"
                        1 -> "1°"
                        2 -> "2°"
                        else -> "3°"
                    }
                    val isBenzylic = carbonNeighbors.any { it.isAromatic }
                    val isAllylic = carbonNeighbors.any { nb ->
                        adj[nb.atomId].orEmpty().any { (_, b2) -> b2.isLocalizedAlkene }
                    }
                    val isAlphaCarbonyl = carbonNeighbors.any { nb ->
                        ctx.isCarbonylClaimed(nb.atomId) ||
                            adj[nb.atomId].orEmpty().any { (n2, b2) -> n2.element == "O" && b2.rawOrder == SynthesisBondOrder.DOUBLE }
                    }
                    val sameCarbonHalCount = adj[cAtom.atomId].orEmpty().count { (nb, _) -> nb.element in HALOGENS }
                    val isGeminal = sameCarbonHalCount >= 2
                    val isVicinal = carbonNeighbors.any { nb ->
                        adj[nb.atomId].orEmpty().any { (n2, _) -> n2.element in HALOGENS }
                    }

                    val activationTags = buildList {
                        add(degLabel)
                        if (isBenzylic) add("Benzylic")
                        if (isAllylic) add("Allylic")
                        if (isAlphaCarbonyl) add("α-Halo Carbonyl")
                        if (isGeminal) add("Geminal Dihalide")
                        if (isVicinal) add("Vicinal Dihalide")
                    }

                    val display = buildString {
                        append(degLabel).append(" Alkyl Halide")
                        if (isBenzylic) append(" (Benzylic)")
                        else if (isAllylic) append(" (Allylic)")
                        else if (isAlphaCarbonyl) append(" (α-Halo)")
                        append(" [").append(hal.element).append("]")
                    }

                    ctx.record(
                        DetectedFunctionalGroup(
                            id = ctx.nextId("alkyl_halide"),
                            type = FunctionalGroupType.ALKYL_HALIDE,
                            displayName = display,
                            coreAtomIds = setOf(hal.atomId, cAtom.atomId),
                            anchorAtomId = hal.atomId,
                            bondIds = setOf(bond.bondId),
                            subClass = activationTags.joinToString(", ")
                        )
                    )
                }
            }
        }
    }

    // --- 11. Alkynes (Terminal vs Internal) ---
    private fun detectAlkynes(
        molecule: PerceivedMolecule,
        adj: Map<Int, List<Pair<PerceivedAtom, PerceivedBond>>>,
        ctx: ClaimedAtomContext
    ) {
        for (bond in molecule.bonds) {
            if (bond.rawOrder != SynthesisBondOrder.TRIPLE) continue
            val a1 = molecule.atomById(bond.atom1Id) ?: continue
            val a2 = molecule.atomById(bond.atom2Id) ?: continue
            if (a1.element != "C" || a2.element != "C") continue

            val c1Subs = adj[a1.atomId].orEmpty().count { (nb, b) -> b.bondId != bond.bondId && nb.element != "H" }
            val c2Subs = adj[a2.atomId].orEmpty().count { (nb, b) -> b.bondId != bond.bondId && nb.element != "H" }
            val isTerminal = c1Subs == 0 || c2Subs == 0

            ctx.record(
                DetectedFunctionalGroup(
                    id = ctx.nextId("alkyne"),
                    type = if (isTerminal) FunctionalGroupType.TERMINAL_ALKYNE else FunctionalGroupType.INTERNAL_ALKYNE,
                    displayName = if (isTerminal) "Terminal Alkyne" else "Internal Alkyne",
                    coreAtomIds = setOf(a1.atomId, a2.atomId),
                    anchorAtomId = a1.atomId,
                    bondIds = setOf(bond.bondId),
                    subClass = if (isTerminal) "Terminal (–C≡CH, acidic proton)" else "Internal (–C≡C–)"
                )
            )
        }
    }

    // --- 12. Strictly Non-Aromatic Alkenes (C=C) ---
    private fun detectAlkenes(
        molecule: PerceivedMolecule,
        adj: Map<Int, List<Pair<PerceivedAtom, PerceivedBond>>>,
        ctx: ClaimedAtomContext
    ) {
        for (bond in molecule.localizedAlkeneBonds) {
            val a1 = molecule.atomById(bond.atom1Id) ?: continue
            val a2 = molecule.atomById(bond.atom2Id) ?: continue

            val c1Others = adj[a1.atomId].orEmpty().filter { (nb, b) -> b.bondId != bond.bondId && nb.element != "H" }
            val c2Others = adj[a2.atomId].orEmpty().filter { (nb, b) -> b.bondId != bond.bondId && nb.element != "H" }
            val totalSubs = c1Others.size + c2Others.size

            val subLabel = when {
                totalSubs == 0 -> "Ethene (Unsubstituted)"
                totalSubs == 1 -> "Monosubstituted / Terminal"
                totalSubs == 2 -> "Disubstituted"
                totalSubs == 3 -> "Trisubstituted"
                else -> "Tetrasubstituted"
            }

            val isStyrene = c1Others.any { it.first.element == "C" && it.first.isAromatic } ||
                c2Others.any { it.first.element == "C" && it.first.isAromatic }

            val isConjugatedDiene = (c1Others + c2Others).any { (nb, b) ->
                nb.element == "C" && isSingleLike(b) &&
                    adj[nb.atomId].orEmpty().any { (_, b2) -> b2.bondId != bond.bondId && b2.isLocalizedAlkene }
            }

            val tags = buildList {
                add(subLabel)
                if (isStyrene) add("Styrene")
                if (isConjugatedDiene) add("Conjugated Diene")
            }

            val display = if (isStyrene) "Terminal Alkene (Styrene)".takeIf { totalSubs == 1 } ?: "Alkene (Styrene)"
            else if (totalSubs == 1) "Terminal Alkene"
            else "Alkene"

            ctx.record(
                DetectedFunctionalGroup(
                    id = ctx.nextId("alkene"),
                    type = FunctionalGroupType.ALKENE,
                    displayName = display,
                    coreAtomIds = setOf(a1.atomId, a2.atomId),
                    anchorAtomId = a1.atomId,
                    bondIds = setOf(bond.bondId),
                    subClass = tags.joinToString(", ")
                )
            )
        }
    }
}
