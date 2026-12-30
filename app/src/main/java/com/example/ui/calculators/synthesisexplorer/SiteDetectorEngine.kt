package com.example.ui.calculators.synthesisexplorer

import kotlin.math.abs
import kotlin.math.min

/**
 * Automatic functional group & clickable C–H / aromatic ring position detector.
 * Operates purely on enriched [SynthesisMolecule] graphs with zero Android dependencies.
 */
object SiteDetectorEngine {

    private val HALOGENS = setOf("F", "Cl", "Br", "I")

    fun detectSites(rawMolecule: SynthesisMolecule): List<ReactiveSite> {
        val molecule = if (rawMolecule.atomProperties.isEmpty()) {
            MolSketchGraphAdapter.enrichProperties(rawMolecule)
        } else {
            rawMolecule
        }
        val atomMap = molecule.atoms.associateBy { it.id }
        val sites = mutableListOf<ReactiveSite>()
        var siteCounter = 1
        fun nextId(prefix: String): String = "${prefix}_${siteCounter++}"

        val claimedOxygens = mutableSetOf<Int>()
        val claimedNitrogens = mutableSetOf<Int>()
        val claimedHalogens = mutableSetOf<Int>()
        val claimedCarbonyls = mutableSetOf<Int>()

        // 1. Nitro groups (-NO2): N bonded to 2 oxygens
        for (atom in molecule.atoms.filter { it.element == "N" }) {
            val incident = molecule.bondsOf(atom.id)
            val oxygenNeighbors = incident.mapNotNull { bond ->
                val other = bond.otherAtom(atom.id)?.let { atomMap[it] }
                if (other?.element == "O") other to bond else null
            }
            if (oxygenNeighbors.size == 2 &&
                (oxygenNeighbors.any { it.second.order == SynthesisBondOrder.DOUBLE } || atom.formalCharge >= 1)
            ) {
                val oIds = oxygenNeighbors.map { it.first.id }
                val bondIds = oxygenNeighbors.map { it.second.id }
                claimedNitrogens.add(atom.id)
                claimedOxygens.addAll(oIds)
                sites += ReactiveSite(
                    id = nextId("nitro"),
                    atomIds = listOf(atom.id) + oIds,
                    bondIds = bondIds,
                    primaryAtomId = atom.id,
                    siteType = SiteType.NITRO,
                    displayName = "Nitro (-NO₂)"
                )
            }
        }

        // 2. Nitriles (-C≡N)
        for (bond in molecule.bonds.filter { it.order == SynthesisBondOrder.TRIPLE }) {
            val a1 = atomMap[bond.atom1Id] ?: continue
            val a2 = atomMap[bond.atom2Id] ?: continue
            val (cAtom, nAtom) = when {
                a1.element == "C" && a2.element == "N" -> a1 to a2
                a2.element == "C" && a1.element == "N" -> a2 to a1
                else -> continue
            }
            claimedNitrogens.add(nAtom.id)
            sites += ReactiveSite(
                id = nextId("nitrile"),
                atomIds = listOf(cAtom.id, nAtom.id),
                bondIds = listOf(bond.id),
                primaryAtomId = cAtom.id,
                siteType = SiteType.NITRILE,
                displayName = "Nitrile (-C≡N)"
            )
        }

        // 3. Carbonyl derivatives (Acid Chloride, Carboxylic Acid, Ester, Amide, Aldehyde, Ketone)
        for (atom in molecule.atoms.filter { it.element == "C" }) {
            val props = molecule.propertiesOf(atom.id) ?: continue
            if (props.isInAromaticRing) continue
            val doubleOBond = molecule.bondsOf(atom.id).firstOrNull { bond ->
                bond.order == SynthesisBondOrder.DOUBLE &&
                    bond.otherAtom(atom.id)?.let { atomMap[it]?.element == "O" } == true
            } ?: continue
            val oAtomId = doubleOBond.otherAtom(atom.id) ?: continue
            if (oAtomId in claimedOxygens) continue

            claimedCarbonyls.add(atom.id)
            claimedOxygens.add(oAtomId)

            val otherBonds = molecule.bondsOf(atom.id).filter { it.id != doubleOBond.id }
            val otherAtoms = otherBonds.mapNotNull { b -> b.otherAtom(atom.id)?.let { atomMap[it]?.let { a -> a to b } } }
                .filter { it.first.element != "H" }

            val acylHalide = otherAtoms.firstOrNull { (a, _) -> a.element == "Cl" || a.element == "Br" }
            val singleO = otherAtoms.firstOrNull { (a, b) -> a.element == "O" && b.order == SynthesisBondOrder.SINGLE && a.id !in claimedOxygens }
            val amideN = otherAtoms.firstOrNull { (a, b) -> a.element == "N" && b.order == SynthesisBondOrder.SINGLE && a.id !in claimedNitrogens }

            when {
                acylHalide != null -> {
                    val (hal, halBond) = acylHalide
                    claimedHalogens.add(hal.id)
                    sites += ReactiveSite(
                        id = nextId("acyl_halide"),
                        atomIds = listOf(atom.id, oAtomId, hal.id),
                        bondIds = listOf(doubleOBond.id, halBond.id),
                        primaryAtomId = atom.id,
                        siteType = SiteType.ACID_CHLORIDE,
                        displayName = "Acid Halide (-CO${hal.element})",
                        subtypeDetail = hal.element
                    )
                }
                singleO != null -> {
                    val (oSingle, oSingleBond) = singleO
                    claimedOxygens.add(oSingle.id)
                    val oHeavyNeighbors = molecule.neighborsOf(oSingle.id)
                        .filter { it.element != "H" && it.id != atom.id }
                    if (oHeavyNeighbors.isEmpty()) {
                        sites += ReactiveSite(
                            id = nextId("acid"),
                            atomIds = listOf(atom.id, oAtomId, oSingle.id),
                            bondIds = listOf(doubleOBond.id, oSingleBond.id),
                            primaryAtomId = atom.id,
                            siteType = SiteType.CARBOXYLIC_ACID,
                            displayName = "Carboxylic Acid (-COOH)"
                        )
                    } else {
                        sites += ReactiveSite(
                            id = nextId("ester"),
                            atomIds = listOf(atom.id, oAtomId, oSingle.id),
                            bondIds = listOf(doubleOBond.id, oSingleBond.id),
                            primaryAtomId = atom.id,
                            siteType = SiteType.ESTER,
                            displayName = "Ester (-COOR)"
                        )
                    }
                }
                amideN != null -> {
                    val (nAtom, nBond) = amideN
                    claimedNitrogens.add(nAtom.id)
                    sites += ReactiveSite(
                        id = nextId("amide"),
                        atomIds = listOf(atom.id, oAtomId, nAtom.id),
                        bondIds = listOf(doubleOBond.id, nBond.id),
                        primaryAtomId = atom.id,
                        siteType = SiteType.AMIDE,
                        displayName = "Amide (-CONR₂)"
                    )
                }
                else -> {
                    val carbonNeighborCount = otherAtoms.count { (a, _) -> a.element == "C" }
                    if (carbonNeighborCount <= 1) {
                        sites += ReactiveSite(
                            id = nextId("aldehyde"),
                            atomIds = listOf(atom.id, oAtomId),
                            bondIds = listOf(doubleOBond.id),
                            primaryAtomId = atom.id,
                            siteType = SiteType.ALDEHYDE,
                            displayName = "Aldehyde (-CHO)"
                        )
                    } else {
                        sites += ReactiveSite(
                            id = nextId("ketone"),
                            atomIds = listOf(atom.id, oAtomId),
                            bondIds = listOf(doubleOBond.id),
                            primaryAtomId = atom.id,
                            siteType = SiteType.KETONE,
                            displayName = "Ketone (C=O)"
                        )
                    }
                }
            }
        }

        // 4. Epoxides (3-membered ring C–O–C)
        for (oAtom in molecule.atoms.filter { it.element == "O" && it.id !in claimedOxygens }) {
            val cNeighbors = molecule.neighborsOf(oAtom.id).filter { it.element == "C" }
            if (cNeighbors.size == 2) {
                val c1 = cNeighbors[0]
                val c2 = cNeighbors[1]
                val ringBond = molecule.bondBetween(c1.id, c2.id)
                if (ringBond != null) {
                    val b1 = molecule.bondBetween(oAtom.id, c1.id)
                    val b2 = molecule.bondBetween(oAtom.id, c2.id)
                    claimedOxygens.add(oAtom.id)
                    sites += ReactiveSite(
                        id = nextId("epoxide"),
                        atomIds = listOf(oAtom.id, c1.id, c2.id),
                        bondIds = listOfNotNull(ringBond.id, b1?.id, b2?.id),
                        primaryAtomId = oAtom.id,
                        siteType = SiteType.EPOXIDE,
                        displayName = "Epoxide (Oxirane)"
                    )
                }
            }
        }

        // 5. Phenols vs Aliphatic Alcohols (1°/2°/3°) vs Ethers
        for (oAtom in molecule.atoms.filter { it.element == "O" && it.id !in claimedOxygens }) {
            val heavyNeighbors = molecule.neighborsOf(oAtom.id).filter { it.element != "H" }
            if (heavyNeighbors.size == 1 && heavyNeighbors[0].element == "C") {
                val cAtom = heavyNeighbors[0]
                val cProps = molecule.propertiesOf(cAtom.id)
                val bond = molecule.bondBetween(oAtom.id, cAtom.id)
                claimedOxygens.add(oAtom.id)
                if (cProps?.isInAromaticRing == true) {
                    sites += ReactiveSite(
                        id = nextId("phenol"),
                        atomIds = listOf(cAtom.id, oAtom.id),
                        bondIds = listOfNotNull(bond?.id),
                        primaryAtomId = oAtom.id,
                        siteType = SiteType.PHENOL,
                        displayName = "Phenol (-OH)",
                        subtypeDetail = "Aromatic OH"
                    )
                } else {
                    val cDegree = molecule.neighborsOf(cAtom.id).count { it.element == "C" }
                    val (type, label) = when {
                        cDegree >= 3 -> SiteType.TERTIARY_ALCOHOL to "3° Alcohol (-OH)"
                        cDegree == 2 -> SiteType.SECONDARY_ALCOHOL to "2° Alcohol (-OH)"
                        else -> SiteType.PRIMARY_ALCOHOL to "1° Alcohol (-OH)"
                    }
                    sites += ReactiveSite(
                        id = nextId("alcohol"),
                        atomIds = listOf(cAtom.id, oAtom.id),
                        bondIds = listOfNotNull(bond?.id),
                        primaryAtomId = oAtom.id,
                        siteType = type,
                        displayName = label
                    )
                }
            } else if (heavyNeighbors.size == 2 && heavyNeighbors.all { it.element == "C" }) {
                val b1 = molecule.bondBetween(oAtom.id, heavyNeighbors[0].id)
                val b2 = molecule.bondBetween(oAtom.id, heavyNeighbors[1].id)
                claimedOxygens.add(oAtom.id)
                val isArylEther = heavyNeighbors.any { molecule.propertiesOf(it.id)?.isInAromaticRing == true }
                sites += ReactiveSite(
                    id = nextId("ether"),
                    atomIds = listOf(heavyNeighbors[0].id, oAtom.id, heavyNeighbors[1].id),
                    bondIds = listOfNotNull(b1?.id, b2?.id),
                    primaryAtomId = oAtom.id,
                    siteType = SiteType.ETHER,
                    displayName = if (isArylEther) "Aryl Ether (Ar–O–R)" else "Ether (R–O–R)"
                )
            }
        }

        // 6. Anilines vs Primary / Secondary Amines
        for (nAtom in molecule.atoms.filter { it.element == "N" && it.id !in claimedNitrogens }) {
            val heavyNeighbors = molecule.neighborsOf(nAtom.id).filter { it.element != "H" }
            if (heavyNeighbors.isEmpty()) continue
            val isOnAromatic = heavyNeighbors.any { molecule.propertiesOf(it.id)?.isInAromaticRing == true }
            val nProps = molecule.propertiesOf(nAtom.id)
            val bondIds = molecule.bondsOf(nAtom.id).map { it.id }
            claimedNitrogens.add(nAtom.id)
            when {
                isOnAromatic -> {
                    val deg = when {
                        heavyNeighbors.size >= 3 -> "3° Aniline (Ar–NR₂)"
                        heavyNeighbors.size == 2 -> "2° Aniline (Ar–NHR)"
                        else -> "Aniline (Ar–NH₂)"
                    }
                    sites += ReactiveSite(
                        id = nextId("aniline"),
                        atomIds = listOf(nAtom.id) + heavyNeighbors.filter { molecule.propertiesOf(it.id)?.isInAromaticRing == true }.map { it.id },
                        bondIds = bondIds,
                        primaryAtomId = nAtom.id,
                        siteType = SiteType.ANILINE,
                        displayName = deg
                    )
                }
                heavyNeighbors.size == 1 && (nProps?.implicitHydrogens ?: 0) >= 2 -> {
                    sites += ReactiveSite(
                        id = nextId("amine1"),
                        atomIds = listOf(nAtom.id, heavyNeighbors[0].id),
                        bondIds = bondIds,
                        primaryAtomId = nAtom.id,
                        siteType = SiteType.PRIMARY_AMINE,
                        displayName = "1° Amine (-NH₂)"
                    )
                }
                heavyNeighbors.size == 2 -> {
                    sites += ReactiveSite(
                        id = nextId("amine2"),
                        atomIds = listOf(nAtom.id),
                        bondIds = bondIds,
                        primaryAtomId = nAtom.id,
                        siteType = SiteType.SECONDARY_AMINE,
                        displayName = "2° Amine (-NHR)"
                    )
                }
            }
        }

        // 7. Aryl Halides vs Alkyl Halides (1°/2°/3°)
        for (hal in molecule.atoms.filter { it.element in HALOGENS && it.id !in claimedHalogens }) {
            val cNeighbor = molecule.neighborsOf(hal.id).firstOrNull { it.element == "C" } ?: continue
            val bond = molecule.bondBetween(hal.id, cNeighbor.id)
            claimedHalogens.add(hal.id)
            if (molecule.propertiesOf(cNeighbor.id)?.isInAromaticRing == true) {
                sites += ReactiveSite(
                    id = nextId("aryl_halide"),
                    atomIds = listOf(cNeighbor.id, hal.id),
                    bondIds = listOfNotNull(bond?.id),
                    primaryAtomId = hal.id,
                    siteType = SiteType.ARYL_HALIDE,
                    displayName = "Aryl Halide (Ar–${hal.element})",
                    subtypeDetail = hal.element
                )
            } else {
                val cDeg = molecule.neighborsOf(cNeighbor.id).count { it.element == "C" }
                val degLabel = when {
                    cDeg >= 3 -> "3°"
                    cDeg == 2 -> "2°"
                    else -> "1°"
                }
                sites += ReactiveSite(
                    id = nextId("alkyl_halide"),
                    atomIds = listOf(cNeighbor.id, hal.id),
                    bondIds = listOfNotNull(bond?.id),
                    primaryAtomId = hal.id,
                    siteType = SiteType.ALKYL_HALIDE,
                    displayName = "$degLabel Alkyl Halide (–${hal.element})",
                    subtypeDetail = "$degLabel ${hal.element}"
                )
            }
        }

        // 8. Thiols (-SH)
        for (sAtom in molecule.atoms.filter { it.element == "S" }) {
            val heavyNeighbors = molecule.neighborsOf(sAtom.id).filter { it.element != "H" }
            if (heavyNeighbors.size == 1 && heavyNeighbors[0].element == "C") {
                val bond = molecule.bondBetween(sAtom.id, heavyNeighbors[0].id)
                sites += ReactiveSite(
                    id = nextId("thiol"),
                    atomIds = listOf(heavyNeighbors[0].id, sAtom.id),
                    bondIds = listOfNotNull(bond?.id),
                    primaryAtomId = sAtom.id,
                    siteType = SiteType.THIOL,
                    displayName = "Thiol (-SH)"
                )
            }
        }

        // 9. Non-aromatic Alkenes (C=C) & Alkynes (C≡C)
        val alkeneCarbonIds = mutableSetOf<Int>()
        for (bond in molecule.bonds) {
            val a1 = atomMap[bond.atom1Id] ?: continue
            val a2 = atomMap[bond.atom2Id] ?: continue
            if (a1.element != "C" || a2.element != "C") continue
            val p1 = molecule.propertiesOf(a1.id) ?: continue
            val p2 = molecule.propertiesOf(a2.id) ?: continue
            val sameAromaticRing = p1.isInAromaticRing && p2.isInAromaticRing &&
                p1.aromaticRingIds.any { it in p2.aromaticRingIds }
            if (sameAromaticRing) continue

            if (bond.order == SynthesisBondOrder.DOUBLE) {
                alkeneCarbonIds.add(a1.id)
                alkeneCarbonIds.add(a2.id)
                val c1Subs = molecule.neighborsOf(a1.id).count { it.element != "H" && it.id != a2.id }
                val c2Subs = molecule.neighborsOf(a2.id).count { it.element != "H" && it.id != a1.id }
                val totalSubs = c1Subs + c2Subs
                val subLabel = when {
                    c1Subs == 0 || c2Subs == 0 -> if (totalSubs == 0) "Ethene" else "Terminal Alkene"
                    totalSubs == 2 -> "Internal Disubstituted"
                    totalSubs == 3 -> "Trisubstituted"
                    else -> "Tetrasubstituted"
                }
                sites += ReactiveSite(
                    id = nextId("alkene"),
                    atomIds = listOf(a1.id, a2.id),
                    bondIds = listOf(bond.id),
                    primaryAtomId = a1.id,
                    siteType = SiteType.ALKENE,
                    displayName = "Alkene (C=C)",
                    subtypeDetail = subLabel
                )
            } else if (bond.order == SynthesisBondOrder.TRIPLE) {
                val c1Subs = molecule.neighborsOf(a1.id).count { it.element != "H" && it.id != a2.id }
                val c2Subs = molecule.neighborsOf(a2.id).count { it.element != "H" && it.id != a1.id }
                val isTerminal = c1Subs == 0 || c2Subs == 0
                sites += ReactiveSite(
                    id = nextId("alkyne"),
                    atomIds = listOf(a1.id, a2.id),
                    bondIds = listOf(bond.id),
                    primaryAtomId = a1.id,
                    siteType = SiteType.ALKYNE,
                    displayName = if (isTerminal) "Terminal Alkyne (–C≡CH)" else "Internal Alkyne (–C≡C–)",
                    subtypeDetail = if (isTerminal) "Terminal" else "Internal"
                )
            }
        }

        // 10. Site-Specific Aromatic C–H Positions (with full EAS directing analysis!)
        val addedAromaticCh = mutableSetOf<Int>()
        for (ring in molecule.aromaticRings) {
            for (i in ring.indices) {
                val atomId = ring[i]
                if (atomId in addedAromaticCh) continue
                val atom = atomMap[atomId] ?: continue
                val props = molecule.propertiesOf(atomId) ?: continue
                if (atom.element == "C" && props.implicitHydrogens >= 1) {
                    addedAromaticCh.add(atomId)
                    val eas = computeEasProfile(molecule, ring, i)
                    sites += ReactiveSite(
                        id = nextId("arom_ch"),
                        atomIds = listOf(atomId),
                        bondIds = emptyList(),
                        primaryAtomId = atomId,
                        siteType = SiteType.AROMATIC_CH,
                        displayName = "Aromatic C–H (${eas.overallStatus})",
                        subtypeDetail = eas.overallStatus,
                        isChSite = true,
                        easProfile = eas
                    )
                }
            }
        }

        // 11. Non-aromatic sp3 C–H positions: Benzylic, Allylic, α-Acidic / Active Methylene, Aliphatic
        val ewgCarbonIds = mutableSetOf<Int>().apply {
            addAll(claimedCarbonyls)
            sites.filter { it.siteType == SiteType.NITRILE }.forEach { add(it.primaryAtomId) }
        }
        val nitroNIds = sites.filter { it.siteType == SiteType.NITRO }.map { it.primaryAtomId }.toSet()

        for (atom in molecule.atoms.filter { it.element == "C" }) {
            val props = molecule.propertiesOf(atom.id) ?: continue
            if (props.isInAromaticRing || props.hybridization != Hybridization.SP3 || props.implicitHydrogens < 1) {
                continue
            }
            val neighbors = molecule.neighborsOf(atom.id).filter { it.element != "H" }
            val isBenzylic = neighbors.any { molecule.propertiesOf(it.id)?.isInAromaticRing == true }
            val isAllylic = neighbors.any { it.id in alkeneCarbonIds }
            val ewgCount = neighbors.count { it.id in ewgCarbonIds || it.id in nitroNIds }
            val cDeg = neighbors.count { it.element == "C" }
            val degLabel = when {
                cDeg >= 3 -> "3°"
                cDeg == 2 -> "2°"
                else -> "1°"
            }

            when {
                isBenzylic -> sites += ReactiveSite(
                    id = nextId("benzylic_ch"),
                    atomIds = listOf(atom.id),
                    bondIds = emptyList(),
                    primaryAtomId = atom.id,
                    siteType = SiteType.BENZYLIC_CH,
                    displayName = "Benzylic C–H ($degLabel)",
                    subtypeDetail = degLabel,
                    isChSite = true
                )
                ewgCount >= 2 -> sites += ReactiveSite(
                    id = nextId("active_ch2"),
                    atomIds = listOf(atom.id),
                    bondIds = emptyList(),
                    primaryAtomId = atom.id,
                    siteType = SiteType.ACTIVE_METHYLENE,
                    displayName = "Active Methylene C–H",
                    subtypeDetail = "Flanked by $ewgCount EWGs",
                    isChSite = true
                )
                ewgCount == 1 -> sites += ReactiveSite(
                    id = nextId("alpha_ch"),
                    atomIds = listOf(atom.id),
                    bondIds = emptyList(),
                    primaryAtomId = atom.id,
                    siteType = SiteType.ALPHA_ACIDIC_CH,
                    displayName = "α-Acidic C–H ($degLabel)",
                    subtypeDetail = "Adjacent to EWG",
                    isChSite = true
                )
                isAllylic -> sites += ReactiveSite(
                    id = nextId("allylic_ch"),
                    atomIds = listOf(atom.id),
                    bondIds = emptyList(),
                    primaryAtomId = atom.id,
                    siteType = SiteType.ALLYLIC_CH,
                    displayName = "Allylic C–H ($degLabel)",
                    subtypeDetail = degLabel,
                    isChSite = true
                )
                else -> sites += ReactiveSite(
                    id = nextId("aliphatic_ch"),
                    atomIds = listOf(atom.id),
                    bondIds = emptyList(),
                    primaryAtomId = atom.id,
                    siteType = SiteType.ALIPHATIC_CH,
                    displayName = "$degLabel Aliphatic C–H",
                    subtypeDetail = degLabel,
                    isChSite = true
                )
            }
        }

        return sites
    }

    private fun computeEasProfile(
        molecule: SynthesisMolecule,
        ring: List<Int>,
        targetIndex: Int
    ): EasSiteProfile {
        val ringSet = ring.toSet()
        val effects = mutableListOf<SubstituentEffect>()
        var hasUnprotectedAniline = false
        var hasFreePhenol = false

        for (j in ring.indices) {
            if (j == targetIndex) continue
            val ringAtomId = ring[j]
            val dist = min(abs(targetIndex - j), ring.size - abs(targetIndex - j))
            val relationship = if (ring.size == 6) {
                when (dist) {
                    1 -> "ortho"
                    2 -> "meta"
                    3 -> "para"
                    else -> continue
                }
            } else {
                when (dist) {
                    1 -> "adjacent"
                    2 -> "remote"
                    else -> continue
                }
            }

            val exocyclic = molecule.neighborsOf(ringAtomId)
                .filter { it.id !in ringSet && it.element != "H" }
            for (sub in exocyclic) {
                val (label, eClass) = classifyRingSubstituent(molecule, sub, ringAtomId)
                if (label == "-NH₂" || label == "-NHR") hasUnprotectedAniline = true
                if (label == "-OH") hasFreePhenol = true
                effects += SubstituentEffect(
                    substituentAtomId = sub.id,
                    substituentLabel = label,
                    relationship = relationship,
                    electronicClass = eClass
                )
            }
        }

        val strongActivators = effects.filter { it.electronicClass == ElectronicClass.STRONG_ACTIVATOR }
        val weakActivators = effects.filter { it.electronicClass == ElectronicClass.WEAK_ACTIVATOR }
        val halogens = effects.filter { it.electronicClass == ElectronicClass.HALOGEN_DEACTIVATOR }
        val strongDeactivators = effects.filter { it.electronicClass == ElectronicClass.STRONG_DEACTIVATOR }

        val hasStrongAct = strongActivators.isNotEmpty()
        val hasStrongDeact = strongDeactivators.isNotEmpty()

        val (fcBlocked, fcReason) = when {
            hasStrongDeact && !hasStrongAct -> {
                val labels = strongDeactivators.map { it.substituentLabel }.distinct().joinToString(", ")
                true to "Strongly deactivated ring ($labels) fails under Friedel-Crafts conditions"
            }
            hasUnprotectedAniline -> true to "Unprotected aniline (-NH₂) forms a Lewis acid–base adduct with AlCl₃, blocking Friedel-Crafts — protect as acetanilide first"
            hasFreePhenol -> true to "Free phenol (-OH) coordinates strongly to AlCl₃ and causes O-acylation/polyalkylation — protect as ether or ester first"
            else -> false to null
        }

        val overallStatus: String
        val summary: String
        val isActivated: Boolean
        val isStronglyDeactivated: Boolean
        val isFavored: Boolean

        when {
            strongActivators.isNotEmpty() -> {
                val op = strongActivators.firstOrNull { it.relationship == "ortho" || it.relationship == "para" }
                val primary = op ?: strongActivators.first()
                isActivated = true
                isStronglyDeactivated = false
                if (op != null) {
                    val relCap = op.relationship.replaceFirstChar { it.uppercase() }
                    overallStatus = "$relCap-Activated by ${op.substituentLabel}"
                    summary = "Strong resonance donation from ${op.substituentLabel} heavily activates this $relCap carbon toward electrophilic aromatic substitution."
                    isFavored = true
                } else {
                    overallStatus = "Meta to ${primary.substituentLabel} (Disfavored)"
                    summary = "Strong o/p director ${primary.substituentLabel} steers substitution away from this meta carbon."
                    isFavored = false
                }
            }
            weakActivators.isNotEmpty() -> {
                val op = weakActivators.firstOrNull { it.relationship == "ortho" || it.relationship == "para" }
                val primary = op ?: weakActivators.first()
                isActivated = true
                isStronglyDeactivated = false
                if (op != null) {
                    val relCap = op.relationship.replaceFirstChar { it.uppercase() }
                    overallStatus = "$relCap-Activated by ${primary.substituentLabel}"
                    summary = "Inductive/hyperconjugative donation from ${primary.substituentLabel} mildly activates this $relCap position."
                    isFavored = true
                } else {
                    overallStatus = "Meta to ${primary.substituentLabel} (Minor)"
                    summary = "Directed weakly to ortho/para by ${primary.substituentLabel}; meta is minor."
                    isFavored = false
                }
            }
            halogens.isNotEmpty() && strongDeactivators.isEmpty() -> {
                val op = halogens.firstOrNull { it.relationship == "ortho" || it.relationship == "para" }
                val primary = op ?: halogens.first()
                isActivated = false
                isStronglyDeactivated = false
                if (op != null) {
                    val relCap = op.relationship.replaceFirstChar { it.uppercase() }
                    overallStatus = "$relCap to ${primary.substituentLabel} (o/p Deactivated)"
                    summary = "${primary.substituentLabel} deactivates inductively but directs electrophiles to ortho/para by resonance."
                    isFavored = true
                } else {
                    overallStatus = "Meta to ${primary.substituentLabel} (Disfavored)"
                    summary = "Halogen ${primary.substituentLabel} directs electrophiles to ortho/para, leaving meta disfavored."
                    isFavored = false
                }
            }
            strongDeactivators.isNotEmpty() -> {
                val metaMatch = strongDeactivators.firstOrNull { it.relationship == "meta" }
                val primary = metaMatch ?: strongDeactivators.first()
                isActivated = false
                isStronglyDeactivated = true
                if (metaMatch != null && strongDeactivators.none { it.relationship == "ortho" || it.relationship == "para" }) {
                    overallStatus = "Meta-Preferred (Deactivated by ${metaMatch.substituentLabel})"
                    summary = "${metaMatch.substituentLabel} strongly deactivates the ring and directs substitution preferentially to this meta position."
                    isFavored = true
                } else {
                    val relCap = primary.relationship.replaceFirstChar { it.uppercase() }
                    overallStatus = "Disfavored ($relCap to ${primary.substituentLabel})"
                    summary = "${primary.substituentLabel} pulls electron density away from this $relCap carbon; substitution favors meta instead."
                    isFavored = false
                }
            }
            else -> {
                overallStatus = "Equivalent Aromatic C–H"
                summary = "Unsubstituted benzene ring — all 6 positions are electronically equivalent."
                isActivated = false
                isStronglyDeactivated = false
                isFavored = true
            }
        }

        return EasSiteProfile(
            overallStatus = overallStatus,
            summary = summary,
            isActivated = isActivated,
            isStronglyDeactivated = isStronglyDeactivated,
            friedelCraftsBlocked = fcBlocked,
            friedelCraftsBlockReason = fcReason,
            isFavoredPosition = isFavored,
            effects = effects
        )
    }

    private fun classifyRingSubstituent(
        molecule: SynthesisMolecule,
        sub: SynthesisAtom,
        attachedRingAtomId: Int
    ): Pair<String, ElectronicClass> {
        val neighbors = molecule.neighborsOf(sub.id).filter { it.id != attachedRingAtomId && it.element != "H" }
        return when (sub.element) {
            "O" -> {
                if (neighbors.isEmpty()) "-OH" to ElectronicClass.STRONG_ACTIVATOR
                else "-OR" to ElectronicClass.STRONG_ACTIVATOR
            }
            "N" -> {
                val bondedToO = neighbors.count { it.element == "O" }
                val bondedToCarbonyl = neighbors.any { nb ->
                    nb.element == "C" && molecule.bondsOf(nb.id).any { b ->
                        b.order == SynthesisBondOrder.DOUBLE &&
                            b.otherAtom(nb.id)?.let { molecule.atomById(it)?.element == "O" } == true
                    }
                }
                when {
                    bondedToO >= 2 -> "-NO₂" to ElectronicClass.STRONG_DEACTIVATOR
                    bondedToCarbonyl -> "-NHCOR" to ElectronicClass.STRONG_ACTIVATOR
                    neighbors.isEmpty() -> "-NH₂" to ElectronicClass.STRONG_ACTIVATOR
                    neighbors.size == 1 -> "-NHR" to ElectronicClass.STRONG_ACTIVATOR
                    else -> "-NR₂" to ElectronicClass.STRONG_ACTIVATOR
                }
            }
            "F", "Cl", "Br", "I" -> "-${sub.element}" to ElectronicClass.HALOGEN_DEACTIVATOR
            "S" -> {
                val doubleOs = molecule.bondsOf(sub.id).count { b ->
                    b.order == SynthesisBondOrder.DOUBLE &&
                        b.otherAtom(sub.id)?.let { molecule.atomById(it)?.element == "O" } == true
                }
                if (doubleOs >= 2) "-SO₃H" to ElectronicClass.STRONG_DEACTIVATOR
                else "-SR" to ElectronicClass.STRONG_ACTIVATOR
            }
            "C" -> {
                val tripleN = molecule.bondsOf(sub.id).any { b ->
                    b.order == SynthesisBondOrder.TRIPLE &&
                        b.otherAtom(sub.id)?.let { molecule.atomById(it)?.element == "N" } == true
                }
                val doubleO = molecule.bondsOf(sub.id).any { b ->
                    b.order == SynthesisBondOrder.DOUBLE &&
                        b.otherAtom(sub.id)?.let { molecule.atomById(it)?.element == "O" } == true
                }
                val fCount = neighbors.count { it.element == "F" }
                val subProps = molecule.propertiesOf(sub.id)
                when {
                    tripleN -> "-CN" to ElectronicClass.STRONG_DEACTIVATOR
                    fCount == 3 -> "-CF₃" to ElectronicClass.STRONG_DEACTIVATOR
                    doubleO -> {
                        val hasOH = neighbors.any { it.element == "O" && molecule.bondsOf(it.id).size == 1 }
                        val hasOR = neighbors.any { it.element == "O" && molecule.bondsOf(it.id).size > 1 }
                        val hasC = neighbors.any { it.element == "C" }
                        val lbl = when {
                            hasOH -> "-COOH"
                            hasOR -> "-COOR"
                            hasC -> "-COR"
                            else -> "-CHO"
                        }
                        lbl to ElectronicClass.STRONG_DEACTIVATOR
                    }
                    subProps?.isInAromaticRing == true -> "-Ph" to ElectronicClass.WEAK_ACTIVATOR
                    else -> "-R" to ElectronicClass.WEAK_ACTIVATOR
                }
            }
            else -> "-${sub.element}" to ElectronicClass.WEAK_ACTIVATOR
        }
    }
}
