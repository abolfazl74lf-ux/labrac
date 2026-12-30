package com.example.ui.calculators.synthesisexplorer

import java.util.ArrayDeque
import java.util.BitSet
import kotlin.math.abs
import kotlin.math.ceil

/**
 * Pure-Kotlin, textbook-accurate Molecular Graph Perception Engine.
 *
 * Performs:
 * 1. Connected-component fragment counting (preserving all fragments).
 * 2. Exact Minimum Cycle Basis / Smallest Set of Smallest Rings (SSSR) for rings of size 3..8,
 *    handling spiro, fused bicyclic, and polycyclic systems without exponential DFS blowup.
 * 3. Iterative Hückel aromaticity perception across explicit AROMATIC bonds, Kekulé 6-membered
 *    rings, 5-membered heterocycles (furan, thiophene, pyrrole, imidazole, oxazole, thiazole),
 *    and fused polycyclic aromatics (naphthalene, indole, quinoline, etc.).
 * 4. Per-atom electronic state: sigma/effective bond order sum, implicit hydrogens,
 *    hybridization (SP / SP2 / SP3), ring membership, and fused junction flags.
 * 5. Valence sanity validation flagging impossible drawings (e.g., 5-bonded C, 3-bonded neutral O,
 *    2-bonded halogen) while cleanly accepting pentavalent & zwitterionic nitro (-N(=O)=O / -[N+](=O)[O-]),
 *    sulfone, sulfoxide, phosphine oxide, and standard formal charges.
 * 6. Hill-system molecular formula (Unicode subscripts) and exact molar mass (g/mol).
 */

data class PerceivedRing(
    val id: Int,
    val atomIds: List<Int>,
    val bondIds: List<Int>,
    val size: Int,
    val isAromatic: Boolean,
    val isHeterocycle: Boolean,
    val isFused: Boolean,
    val piElectronCount: Int,
    val aromaticReason: String? = null
)

data class PerceivedAtom(
    val atomId: Int,
    val element: String,
    val formalCharge: Int,
    val explicitHCount: Int,
    val heavyNeighborCount: Int,
    val totalNeighborCount: Int,
    val bondOrderSum: Double,
    val implicitHydrogens: Int,
    val hybridization: Hybridization,
    val ringIds: Set<Int>,
    val smallestRingSize: Int?,
    val isAromatic: Boolean,
    val isFusedRingJunction: Boolean,
    val isLonePairDonorToAromatic: Boolean,
    val fragmentIndex: Int,
    val neighborAtomIds: List<Int>
)

data class PerceivedBond(
    val bondId: Int,
    val atom1Id: Int,
    val atom2Id: Int,
    val rawOrder: SynthesisBondOrder,
    val isAromatic: Boolean,
    val effectiveOrder: Double,
    val isLocalizedAlkene: Boolean,
    val ringIds: Set<Int>,
    val isFusedBond: Boolean
)

enum class WarningSeverity {
    INFO,
    WARNING,
    ERROR
}

data class ValenceWarning(
    val atomId: Int,
    val element: String,
    val observedBondOrderSum: Double,
    val expectedValence: String,
    val message: String,
    val severity: WarningSeverity = WarningSeverity.WARNING
)

data class PerceivedMolecule(
    val atoms: List<PerceivedAtom>,
    val bonds: List<PerceivedBond>,
    val rings: List<PerceivedRing>,
    val fragmentCount: Int,
    val molecularFormulaUnicode: String,
    val molarMass: Double,
    val valenceWarnings: List<ValenceWarning>,
    val atomMap: Map<Int, PerceivedAtom> = atoms.associateBy { it.atomId },
    val bondMap: Map<Int, PerceivedBond> = bonds.associateBy { it.bondId }
) {
    val aromaticRings: List<PerceivedRing> get() = rings.filter { it.isAromatic }
    val localizedAlkeneBonds: List<PerceivedBond> get() = bonds.filter { it.isLocalizedAlkene }
    fun atomById(id: Int): PerceivedAtom? = atomMap[id]
    fun bondById(id: Int): PerceivedBond? = bondMap[id]
}

object MolecularPerceptionEngine {

    private const val MIN_RING_SIZE = 3
    private const val MAX_RING_SIZE = 8

    private val KNOWN_ELEMENTS = setOf(
        "C", "H", "O", "N", "S", "P", "F", "Cl", "Br", "I",
        "B", "Si", "Li", "Mg", "Na", "K", "Ca", "Fe", "Cu",
        "Zn", "Al", "Sn", "Se", "Pd", "Ag", "Pt"
    )

    private val ATOMIC_WEIGHTS = mapOf(
        "H" to 1.008,
        "B" to 10.81,
        "C" to 12.011,
        "N" to 14.007,
        "O" to 15.999,
        "F" to 18.998,
        "Na" to 22.990,
        "Mg" to 24.305,
        "Al" to 26.982,
        "Si" to 28.085,
        "P" to 30.974,
        "S" to 32.06,
        "Cl" to 35.45,
        "K" to 39.098,
        "Ca" to 40.078,
        "Fe" to 55.845,
        "Cu" to 63.546,
        "Zn" to 65.38,
        "Se" to 78.971,
        "Br" to 79.904,
        "Pd" to 106.42,
        "Ag" to 107.868,
        "Sn" to 118.71,
        "I" to 126.904,
        "Pt" to 195.084,
        "Li" to 6.94
    )

    private val ELEMENT_NAMES = mapOf(
        "C" to "Carbon",
        "H" to "Hydrogen",
        "N" to "Nitrogen",
        "O" to "Oxygen",
        "S" to "Sulfur",
        "P" to "Phosphorus",
        "B" to "Boron",
        "Si" to "Silicon",
        "F" to "Fluorine",
        "Cl" to "Chlorine",
        "Br" to "Bromine",
        "I" to "Iodine",
        "Li" to "Lithium",
        "Mg" to "Magnesium",
        "Na" to "Sodium",
        "K" to "Potassium"
    )

    private val AROMATIC_CAPABLE_ELEMENTS = setOf("C", "N", "O", "S")
    private val HALOGENS = setOf("F", "Cl", "Br", "I")

    private val SUBSCRIPTS = mapOf(
        '0' to '₀', '1' to '₁', '2' to '₂', '3' to '₃', '4' to '₄',
        '5' to '₅', '6' to '₆', '7' to '₇', '8' to '₈', '9' to '₉'
    )

    fun normalizeElementSymbol(raw: String): String {
        val cleaned = raw.trim()
        if (cleaned.isEmpty()) return "C"
        val canonical = cleaned.lowercase().replaceFirstChar { it.uppercaseChar() }
        if (canonical in KNOWN_ELEMENTS) return canonical
        // Strip accidental trailing digits/charges if any slipped in (e.g., "C1" -> "C")
        val lettersOnly = cleaned.takeWhile { it.isLetter() }
        if (lettersOnly.isNotEmpty()) {
            val lettersCanon = lettersOnly.lowercase().replaceFirstChar { it.uppercaseChar() }
            if (lettersCanon in KNOWN_ELEMENTS) return lettersCanon
            return lettersCanon
        }
        return canonical
    }

    fun perceive(rawMolecule: SynthesisMolecule): PerceivedMolecule {
        if (rawMolecule.atoms.isEmpty()) {
            return PerceivedMolecule(
                atoms = emptyList(),
                bonds = emptyList(),
                rings = emptyList(),
                fragmentCount = 0,
                molecularFormulaUnicode = "",
                molarMass = 0.0,
                valenceWarnings = emptyList()
            )
        }

        // 1. Normalize atoms & sanitize simple bond graph (skip self-loops & invalid refs, deduplicate parallel edges)
        val normAtoms = rawMolecule.atoms.map { a ->
            a.copy(element = normalizeElementSymbol(a.element))
        }
        val atomInputMap = normAtoms.associateBy { it.id }

        val uniqueBondsByPair = LinkedHashMap<Pair<Int, Int>, SynthesisBond>()
        for (bond in rawMolecule.bonds) {
            if (bond.atom1Id == bond.atom2Id) continue
            if (bond.atom1Id !in atomInputMap || bond.atom2Id !in atomInputMap) continue
            val pairKey = if (bond.atom1Id < bond.atom2Id) {
                bond.atom1Id to bond.atom2Id
            } else {
                bond.atom2Id to bond.atom1Id
            }
            val existing = uniqueBondsByPair[pairKey]
            if (existing == null || bond.order.numericOrder() > existing.order.numericOrder()) {
                uniqueBondsByPair[pairKey] = bond
            }
        }
        val cleanBonds = uniqueBondsByPair.values.toList()
        val bondByPair = HashMap<Pair<Int, Int>, SynthesisBond>(cleanBonds.size * 2)
        val adjacency = HashMap<Int, MutableList<Pair<Int, SynthesisBond>>>(normAtoms.size * 2)
        for (atom in normAtoms) {
            adjacency[atom.id] = mutableListOf()
        }
        for (bond in cleanBonds) {
            val pairKey = if (bond.atom1Id < bond.atom2Id) {
                bond.atom1Id to bond.atom2Id
            } else {
                bond.atom2Id to bond.atom1Id
            }
            bondByPair[pairKey] = bond
            adjacency[bond.atom1Id]?.add(bond.atom2Id to bond)
            adjacency[bond.atom2Id]?.add(bond.atom1Id to bond)
        }

        fun lookupBond(u: Int, v: Int): SynthesisBond? {
            val key = if (u < v) u to v else v to u
            return bondByPair[key]
        }

        // 2. Connected components (keeps all fragments, including single-atom fragments)
        val fragmentOfAtom = HashMap<Int, Int>(normAtoms.size * 2)
        var fragmentCount = 0
        for (atom in normAtoms) {
            if (atom.id in fragmentOfAtom) continue
            val queue = ArrayDeque<Int>()
            queue.add(atom.id)
            fragmentOfAtom[atom.id] = fragmentCount
            while (queue.isNotEmpty()) {
                val curr = queue.removeFirst()
                for ((nb, _) in adjacency[curr].orEmpty()) {
                    if (nb !in fragmentOfAtom) {
                        fragmentOfAtom[nb] = fragmentCount
                        queue.add(nb)
                    }
                }
            }
            fragmentCount++
        }

        // 3. Exact SSSR / Minimum Cycle Basis for rings of size 3..8 (Horton + GF(2) Gaussian elimination)
        val rawRings = findMinimumCycleBasis(normAtoms, cleanBonds, adjacency, ::lookupBond)

        // 4. Iterative Hückel Aromaticity Perception (supports explicit AROMATIC, Kekulé 6-rings, 5-ring heterocycles, fused aromatics)
        val ringResults = perceiveAromaticity(rawRings, atomInputMap, adjacency, ::lookupBond)

        // Map ring membership onto atoms and bonds
        val atomRingIds = HashMap<Int, MutableSet<Int>>()
        val bondRingIds = HashMap<Int, MutableSet<Int>>()
        val aromaticAtomIds = mutableSetOf<Int>()
        val aromaticBondIds = mutableSetOf<Int>()
        val lonePairDonorAtomIds = mutableSetOf<Int>()

        for (ring in ringResults) {
            for (aid in ring.atomIds) {
                atomRingIds.getOrPut(aid) { mutableSetOf() }.add(ring.id)
                if (ring.isAromatic) aromaticAtomIds.add(aid)
            }
            for (bid in ring.bondIds) {
                bondRingIds.getOrPut(bid) { mutableSetOf() }.add(ring.id)
                if (ring.isAromatic) aromaticBondIds.add(bid)
            }
            lonePairDonorAtomIds.addAll(ring.lonePairDonors)
        }

        val perceivedRings = ringResults.map { r ->
            val isFused = r.atomIds.any { (atomRingIds[it]?.size ?: 0) >= 2 }
            PerceivedRing(
                id = r.id,
                atomIds = r.atomIds,
                bondIds = r.bondIds,
                size = r.atomIds.size,
                isAromatic = r.isAromatic,
                isHeterocycle = r.atomIds.any { atomInputMap[it]?.element != "C" },
                isFused = isFused,
                piElectronCount = r.piElectronCount,
                aromaticReason = r.aromaticReason
            )
        }

        // 5. Build PerceivedBonds and distinguish localized C=C alkenes from aromatic ring bonds
        val perceivedBonds = cleanBonds.map { bond ->
            val ringsForBond = bondRingIds[bond.id]?.toSet().orEmpty()
            val isArom = bond.id in aromaticBondIds || bond.order == SynthesisBondOrder.AROMATIC
            val effectiveOrder = if (isArom) 1.5 else bond.order.numericOrder()
            val a1 = atomInputMap[bond.atom1Id]
            val a2 = atomInputMap[bond.atom2Id]
            val isLocalizedAlkene = !isArom &&
                bond.order == SynthesisBondOrder.DOUBLE &&
                a1?.element == "C" &&
                a2?.element == "C"
            PerceivedBond(
                bondId = bond.id,
                atom1Id = bond.atom1Id,
                atom2Id = bond.atom2Id,
                rawOrder = bond.order,
                isAromatic = isArom,
                effectiveOrder = effectiveOrder,
                isLocalizedAlkene = isLocalizedAlkene,
                ringIds = ringsForBond,
                isFusedBond = ringsForBond.size >= 2
            )
        }
        val perceivedBondMap = perceivedBonds.associateBy { it.bondId }

        // 6. Recognize valid hypervalent / dipolar groups (nitro, sulfone, sulfoxide, phosphine oxide, etc.)
        val nitroNitrogenIds = detectNitroNitrogens(normAtoms, atomInputMap, adjacency)
        val nitroOxygenIds = mutableSetOf<Int>()
        for (nId in nitroNitrogenIds) {
            for ((nbId, _) in adjacency[nId].orEmpty()) {
                if (atomInputMap[nbId]?.element == "O") nitroOxygenIds.add(nbId)
            }
        }

        // 7. Build PerceivedAtoms & Valence Warnings
        val valenceWarnings = mutableListOf<ValenceWarning>()
        val perceivedAtoms = normAtoms.map { atom ->
            val incident = adjacency[atom.id].orEmpty()
            val explicitH = incident.count { atomInputMap[it.first]?.element == "H" }
            val heavyNeighbors = incident.count { atomInputMap[it.first]?.element != "H" }
            val rIds = atomRingIds[atom.id]?.toSet().orEmpty()
            val smallestRing = rIds.mapNotNull { id -> perceivedRings.firstOrNull { it.id == id }?.size }.minOrNull()
            val isArom = atom.id in aromaticAtomIds
            val isDonor = atom.id in lonePairDonorAtomIds
            val isFusedJunction = rIds.size >= 2

            val aromaticIncidentCount = incident.count { perceivedBondMap[it.second.id]?.isAromatic == true }
            val hasExplicitDelocalizedBond = incident.any { it.second.order == SynthesisBondOrder.AROMATIC }
            val rawKekuleSum = incident.sumOf { it.second.order.numericOrder() }

            val exocyclicBondSum = incident.sumOf { (_, bond) ->
                if (perceivedBondMap[bond.id]?.isAromatic == true) 0.0 else bond.order.numericOrder()
            }

            // Effective bond-order sum:
            // - For lone-pair donors in aromatic rings (pyrrole NH, furan O, thiophene S):
            //   each aromatic ring bond is a sigma bond (1.0), lone pair fills the p-orbital.
            // - For non-donor aromatic atoms (benzene C, pyridine N, naphthalene junction C):
            //   2 aromatic bonds = 3.0; 3 aromatic bonds (fused junction) = 4.0 (1 double + 2 single in Kekulé).
            // - Otherwise, sum raw bond orders.
            val effectiveBondSum = when {
                isDonor && aromaticIncidentCount >= 2 -> aromaticIncidentCount.toDouble() + exocyclicBondSum
                isArom && aromaticIncidentCount == 2 -> 3.0 + exocyclicBondSum
                isArom && aromaticIncidentCount >= 3 -> 4.0 + exocyclicBondSum
                else -> incident.sumOf { (_, bond) ->
                    val pb = perceivedBondMap[bond.id]
                    if (pb?.isAromatic == true) 1.5 else bond.order.numericOrder()
                }
            }

            // Use raw Kekulé sum if strictly higher on non-delocalized drawings to avoid masking valence bugs
            val validationSum = if (!hasExplicitDelocalizedBond && rawKekuleSum > effectiveBondSum) {
                rawKekuleSum
            } else {
                effectiveBondSum
            }

            val isNitroN = atom.id in nitroNitrogenIds
            val implicitH = computeImplicitHydrogens(
                element = atom.element,
                formalCharge = atom.formalCharge,
                effectiveBondOrderSum = effectiveBondSum,
                isNitroNitrogen = isNitroN,
                isLonePairDonor = isDonor
            )

            val nonAromDoubleCount = incident.count { (_, bond) ->
                perceivedBondMap[bond.id]?.isAromatic != true && bond.order == SynthesisBondOrder.DOUBLE
            }
            val tripleCount = incident.count { it.second.order == SynthesisBondOrder.TRIPLE }
            val hasConjugatedHeteroatomLonePair = isAmideOrEsterOrEnoneHeteroatom(
                atom = atom,
                incident = incident,
                atomMap = atomInputMap,
                adjacency = adjacency
            )

            val hybridization = when {
                isNitroN -> Hybridization.SP2
                tripleCount >= 1 || (nonAromDoubleCount >= 2 && atom.element != "S" && atom.element != "P") -> Hybridization.SP
                isArom || nonAromDoubleCount >= 1 || isDonor || hasConjugatedHeteroatomLonePair -> Hybridization.SP2
                else -> Hybridization.SP3
            }

            checkValence(
                atom = atom,
                bondOrderSum = validationSum,
                isNitroN = isNitroN,
                isNitroO = atom.id in nitroOxygenIds,
                isAromatic = isArom,
                isDonor = isDonor
            )?.let { valenceWarnings += it }

            PerceivedAtom(
                atomId = atom.id,
                element = atom.element,
                formalCharge = atom.formalCharge,
                explicitHCount = explicitH,
                heavyNeighborCount = heavyNeighbors,
                totalNeighborCount = incident.size,
                bondOrderSum = effectiveBondSum,
                implicitHydrogens = implicitH,
                hybridization = hybridization,
                ringIds = rIds,
                smallestRingSize = smallestRing,
                isAromatic = isArom,
                isFusedRingJunction = isFusedJunction,
                isLonePairDonorToAromatic = isDonor,
                fragmentIndex = fragmentOfAtom[atom.id] ?: 0,
                neighborAtomIds = incident.map { it.first }
            )
        }

        val (formula, molarMass) = computeFormulaAndMass(perceivedAtoms)

        return PerceivedMolecule(
            atoms = perceivedAtoms,
            bonds = perceivedBonds,
            rings = perceivedRings,
            fragmentCount = fragmentCount,
            molecularFormulaUnicode = formula,
            molarMass = molarMass,
            valenceWarnings = valenceWarnings
        )
    }

    /**
     * Exact Minimum Cycle Basis (Horton algorithm restricted to 3..8-membered rings)
     * using GF(2) Gaussian elimination over edge-incidence vectors.
     */
    private fun findMinimumCycleBasis(
        atoms: List<SynthesisAtom>,
        bonds: List<SynthesisBond>,
        adjacency: Map<Int, List<Pair<Int, SynthesisBond>>>,
        lookupBond: (Int, Int) -> SynthesisBond?
    ): List<List<Int>> {
        if (bonds.isEmpty()) return emptyList()

        val bondIndexById = HashMap<Int, Int>(bonds.size * 2)
        bonds.forEachIndexed { idx, b -> bondIndexById[b.id] = idx }

        val candidatesByKey = LinkedHashMap<Set<Int>, List<Int>>()

        for (root in atoms) {
            val dist = HashMap<Int, Int>()
            val parent = HashMap<Int, Int>()
            val queue = ArrayDeque<Int>()

            dist[root.id] = 0
            parent[root.id] = -1
            queue.add(root.id)

            while (queue.isNotEmpty()) {
                val u = queue.removeFirst()
                val du = dist.getValue(u)
                if (du >= MAX_RING_SIZE / 2 + 1) continue // cannot participate in <= 8-ring with shorter path through root
                for ((v, _) in adjacency[u].orEmpty()) {
                    if (v !in dist) {
                        dist[v] = du + 1
                        parent[v] = u
                        queue.add(v)
                    }
                }
            }

            // Reconstruct tree path from root -> node
            fun pathToRoot(node: Int): List<Int> {
                val p = mutableListOf<Int>()
                var curr = node
                while (curr != -1) {
                    p.add(curr)
                    curr = parent[curr] ?: -1
                }
                return p // [node, ..., root]
            }

            for (bond in bonds) {
                val u = bond.atom1Id
                val v = bond.atom2Id
                val du = dist[u] ?: continue
                val dv = dist[v] ?: continue
                // Skip tree edges
                if (parent[u] == v || parent[v] == u) continue
                val cycleLen = du + dv + 1
                if (cycleLen !in MIN_RING_SIZE..MAX_RING_SIZE) continue

                val pu = pathToRoot(u)
                val pv = pathToRoot(v)
                // Must share ONLY root to form a simple fundamental cycle
                val puSet = pu.toSet()
                var sharedCount = 0
                for (x in pv) {
                    if (x in puSet) sharedCount++
                }
                if (sharedCount != 1) continue

                // Order: root -> ... -> u -> v -> ... -> (before root)
                val ordered = pu.asReversed() + pv.dropLast(1)
                val key = ordered.toSet()
                if (key.size == ordered.size && key !in candidatesByKey) {
                    candidatesByKey[key] = ordered
                }
            }
        }

        // Also capture any 3..8-rings directly via edge-exclusion BFS in case a short ring
        // sits asymmetrically on a larger scaffold
        for (bond in bonds) {
            val u = bond.atom1Id
            val v = bond.atom2Id
            val dist = HashMap<Int, Int>()
            val parent = HashMap<Int, Int>()
            val queue = ArrayDeque<Int>()
            dist[u] = 0
            parent[u] = -1
            queue.add(u)
            var found = false
            while (queue.isNotEmpty() && !found) {
                val curr = queue.removeFirst()
                val dc = dist.getValue(curr)
                if (dc >= MAX_RING_SIZE - 1) continue
                for ((nb, b) in adjacency[curr].orEmpty()) {
                    if (b.id == bond.id) continue
                    if (nb !in dist) {
                        dist[nb] = dc + 1
                        parent[nb] = curr
                        if (nb == v) {
                            found = true
                            break
                        }
                        queue.add(nb)
                    }
                }
            }
            if (found) {
                val path = mutableListOf<Int>()
                var curr = v
                while (curr != -1) {
                    path.add(curr)
                    curr = parent[curr] ?: -1
                }
                if (path.size in MIN_RING_SIZE..MAX_RING_SIZE) {
                    val key = path.toSet()
                    if (key !in candidatesByKey) {
                        candidatesByKey[key] = path.asReversed()
                    }
                }
            }
        }

        // Sort smallest first, deterministically
        val sortedCandidates = candidatesByKey.values.sortedWith(
            compareBy<List<Int>> { it.size }
                .thenBy { it.minOrNull() ?: 0 }
                .thenBy { it.sorted().joinToString(",") }
        )

        // GF(2) Gaussian elimination to extract linearly independent basis (SSSR)
        val basis = mutableListOf<Pair<Int, BitSet>>() // (pivotBit, vector)
        val selectedRings = mutableListOf<List<Int>>()

        for (cycle in sortedCandidates) {
            val vec = BitSet(bonds.size)
            var valid = true
            for (i in cycle.indices) {
                val a = cycle[i]
                val b = cycle[(i + 1) % cycle.size]
                val edge = lookupBond(a, b)
                val edgeIdx = edge?.let { bondIndexById[it.id] }
                if (edgeIdx == null) {
                    valid = false
                    break
                }
                vec.flip(edgeIdx)
            }
            if (!valid || vec.isEmpty) continue

            val reduced = vec.clone() as BitSet
            for ((pivot, bVec) in basis) {
                if (reduced.get(pivot)) {
                    reduced.xor(bVec)
                }
            }
            if (!reduced.isEmpty) {
                val newPivot = reduced.nextSetBit(0)
                basis.add(newPivot to reduced)
                selectedRings.add(cycle)
            }
        }

        return selectedRings
    }

    private data class MutableRingState(
        val id: Int,
        val atomIds: List<Int>,
        val bondIds: List<Int>,
        var isAromatic: Boolean = false,
        var piElectronCount: Int = 0,
        var aromaticReason: String? = null,
        val lonePairDonors: MutableSet<Int> = mutableSetOf()
    )

    private fun perceiveAromaticity(
        rawRings: List<List<Int>>,
        atomMap: Map<Int, SynthesisAtom>,
        adjacency: Map<Int, List<Pair<Int, SynthesisBond>>>,
        lookupBond: (Int, Int) -> SynthesisBond?
    ): List<MutableRingState> {
        val states = rawRings.mapIndexed { idx, cycle ->
            val bIds = cycle.indices.mapNotNull { i ->
                lookupBond(cycle[i], cycle[(i + 1) % cycle.size])?.id
            }
            MutableRingState(id = idx, atomIds = cycle, bondIds = bIds)
        }

        val aromaticBonds = mutableSetOf<Int>()
        val aromaticAtoms = mutableSetOf<Int>()

        // Pass 0: Mark explicitly AROMATIC rings (all ring bonds drawn as DELOCALIZED/AROMATIC)
        for (ring in states) {
            if (ring.bondIds.size != ring.atomIds.size) continue
            val bonds = ring.atomIds.indices.mapNotNull { i ->
                lookupBond(ring.atomIds[i], ring.atomIds[(i + 1) % ring.atomIds.size])
            }
            if (bonds.isNotEmpty() && bonds.all { it.order == SynthesisBondOrder.AROMATIC }) {
                ring.isAromatic = true
                ring.piElectronCount = if (ring.atomIds.size in 5..6) 6 else ring.atomIds.size
                ring.aromaticReason = "Explicit aromatic bond notation"
                aromaticBonds.addAll(ring.bondIds)
                aromaticAtoms.addAll(ring.atomIds)

                // Identify lone-pair donor(s) in 5-membered explicitly aromatic heterocycles
                if (ring.atomIds.size == 5) {
                    val osDonors = ring.atomIds.filter { id ->
                        val el = atomMap[id]?.element
                        el == "O" || el == "S"
                    }
                    if (osDonors.isNotEmpty()) {
                        ring.lonePairDonors.addAll(osDonors.take(1))
                    } else {
                        // Prefer 3-heavy-bonded N (e.g. N-methylpyrrole), otherwise pick first unsubstituted N
                        val nAtoms = ring.atomIds.filter { atomMap[it]?.element == "N" }
                        val nDonor = nAtoms.firstOrNull { id ->
                            adjacency[id].orEmpty().count { atomMap[it.first]?.element != "H" } >= 3
                        } ?: nAtoms.firstOrNull()
                        if (nDonor != null) ring.lonePairDonors.add(nDonor)
                    }
                }
            }
        }

        // Fixed-point passes for Kekulé 6-membered rings, 5-membered heterocycles, and fused aromatics
        var changed = true
        var safetyIterations = 0
        while (changed && safetyIterations < states.size + 4) {
            changed = false
            safetyIterations++

            for (ring in states) {
                if (ring.isAromatic) continue
                if (ring.atomIds.size != 6 && ring.atomIds.size != 5) continue
                if (ring.atomIds.any { atomMap[it]?.element !in AROMATIC_CAPABLE_ELEMENTS }) continue

                val bonds = ring.atomIds.indices.mapNotNull { i ->
                    lookupBond(ring.atomIds[i], ring.atomIds[(i + 1) % ring.atomIds.size])
                }
                if (bonds.size != ring.atomIds.size) continue
                if (bonds.any { it.order == SynthesisBondOrder.TRIPLE }) continue

                val piCheck = if (ring.atomIds.size == 6) {
                    evaluateSixMemberedAromatic(ring.atomIds, bonds, atomMap, adjacency, aromaticBonds, aromaticAtoms)
                } else {
                    evaluateFiveMemberedAromatic(ring.atomIds, bonds, atomMap, adjacency, aromaticBonds, aromaticAtoms)
                }

                if (piCheck != null) {
                    ring.isAromatic = true
                    ring.piElectronCount = 6
                    ring.aromaticReason = piCheck.reason
                    ring.lonePairDonors.addAll(piCheck.donors)
                    aromaticBonds.addAll(ring.bondIds)
                    aromaticAtoms.addAll(ring.atomIds)
                    changed = true
                }
            }
        }

        return states
    }

    private data class AromaticMatch(val reason: String, val donors: Set<Int> = emptySet())

    private fun evaluateSixMemberedAromatic(
        cycle: List<Int>,
        bonds: List<SynthesisBond>,
        atomMap: Map<Int, SynthesisAtom>,
        adjacency: Map<Int, List<Pair<Int, SynthesisBond>>>,
        knownAromaticBonds: Set<Int>,
        knownAromaticAtoms: Set<Int>
    ): AromaticMatch? {
        // Every atom in a 6-membered Hückel aromatic ring must be C or pyridine-like N (not O or S)
        if (cycle.any { aid ->
                val el = atomMap[aid]?.element
                el != "C" && el != "N"
            }
        ) {
            return null
        }

        // Reject if any ring atom has an sp3 CH2 (single bonds only to all neighbors and not aromatic)
        // Check endocyclic double/aromatic bonds first
        val doublePositions = bonds.mapIndexedNotNull { idx, b ->
            if (b.order == SynthesisBondOrder.DOUBLE && b.id !in knownAromaticBonds) idx else null
        }
        val aromaticPositions = bonds.mapIndexedNotNull { idx, b ->
            if (b.order == SynthesisBondOrder.AROMATIC || b.id in knownAromaticBonds) idx else null
        }

        // Case 1: Classic Kekulé alternating 3 double bonds
        if (doublePositions.size == 3 &&
            (doublePositions == listOf(0, 2, 4) || doublePositions == listOf(1, 3, 5))
        ) {
            return AromaticMatch("Hückel 6π-electron Kekulé 6-membered ring")
        }

        // Case 2: All 6 atoms have p-orbitals participating (either via an endocyclic double/aromatic bond
        // or being already part of a fused aromatic ring), with zero non-aromatic sp3 atoms.
        if (aromaticPositions.isNotEmpty() || doublePositions.size >= 2) {
            var piCoveredCount = 0
            for (i in cycle.indices) {
                val aid = cycle[i]
                val prevBond = bonds[(i + 5) % 6]
                val nextBond = bonds[i]
                val hasRingPi = prevBond.order == SynthesisBondOrder.DOUBLE ||
                    nextBond.order == SynthesisBondOrder.DOUBLE ||
                    prevBond.order == SynthesisBondOrder.AROMATIC ||
                    nextBond.order == SynthesisBondOrder.AROMATIC ||
                    prevBond.id in knownAromaticBonds ||
                    nextBond.id in knownAromaticBonds ||
                    aid in knownAromaticAtoms
                if (hasRingPi) {
                    piCoveredCount++
                }
            }
            val totalPiLikeBonds = (doublePositions + aromaticPositions).distinct().size
            // Ensure no double bonds are cumulated (adjacent double bonds like allene inside ring)
            val hasAdjacentNonAromDoubles = doublePositions.any { idx ->
                val nextIdx = (idx + 1) % 6
                nextIdx in doublePositions
            }
            if (!hasAdjacentNonAromDoubles && piCoveredCount == 6 && totalPiLikeBonds >= 3) {
                return AromaticMatch("Fused / conjugated 6π-electron aromatic ring")
            }
        }

        // Also handle fused Kekulé resonance form like symmetric naphthalene where ring A has
        // 2 endocyclic double bonds (1=2, 3=4) and both fusion carbons (5, 6) are already aromatic
        if (doublePositions.size == 2 && aromaticPositions.size >= 1) {
            val coveredAtoms = mutableSetOf<Int>()
            for (dIdx in doublePositions) {
                coveredAtoms.add(cycle[dIdx])
                coveredAtoms.add(cycle[(dIdx + 1) % 6])
            }
            for (aIdx in aromaticPositions) {
                coveredAtoms.add(cycle[aIdx])
                coveredAtoms.add(cycle[(aIdx + 1) % 6])
            }
            if (coveredAtoms.size == 6) {
                // Verify each remaining atom isn't carrying an exocyclic triple bond
                val ok = cycle.all { aid ->
                    adjacency[aid].orEmpty().none { it.second.order == SynthesisBondOrder.TRIPLE }
                }
                if (ok) {
                    return AromaticMatch("Fused 6π-electron aromatic ring")
                }
            }
        }

        return null
    }

    private fun evaluateFiveMemberedAromatic(
        cycle: List<Int>,
        bonds: List<SynthesisBond>,
        atomMap: Map<Int, SynthesisAtom>,
        adjacency: Map<Int, List<Pair<Int, SynthesisBond>>>,
        knownAromaticBonds: Set<Int>,
        knownAromaticAtoms: Set<Int>
    ): AromaticMatch? {
        // Need 5 positions: 2 double/aromatic pi bonds (= 4 pi electrons) + 1 lone-pair donor (O, S, or single-bonded N = 2 pi electrons)
        val coveredByPi = mutableSetOf<Int>()
        var piBondCount = 0

        for (i in 0 until 5) {
            val b = bonds[i]
            val isPi = b.order == SynthesisBondOrder.DOUBLE ||
                b.order == SynthesisBondOrder.AROMATIC ||
                b.id in knownAromaticBonds
            if (isPi) {
                piBondCount++
                coveredByPi.add(cycle[i])
                coveredByPi.add(cycle[(i + 1) % 5])
            }
        }

        // Case A: Standard 5-membered heterocycle (furan, thiophene, pyrrole, imidazole, oxazole, thiazole)
        // Two non-adjacent pi bonds cover 4 atoms, leaving exactly 1 heteroatom donor!
        val uncovered = cycle.filter { it !in coveredByPi }
        if (uncovered.size == 1 && piBondCount == 2) {
            val donorId = uncovered.first()
            val donorAtom = atomMap[donorId] ?: return null
            val el = donorAtom.element
            val isValidDonor = when (el) {
                "O", "S" -> donorAtom.formalCharge == 0 && adjacency[donorId].orEmpty().none { it.second.order == SynthesisBondOrder.DOUBLE }
                "N" -> donorAtom.formalCharge == 0 && adjacency[donorId].orEmpty().none { it.second.order == SynthesisBondOrder.DOUBLE }
                else -> false
            }
            if (isValidDonor) {
                return AromaticMatch(
                    reason = "Hückel 6π-electron 5-membered aromatic heterocycle ($el lone pair)",
                    donors = setOf(donorId)
                )
            }
        }

        // Case B: Fused 5-membered ring (e.g., indole, benzofuran, benzothiophene)
        // One endocyclic pi bond (e.g., C2=C3) + one shared aromatic bond (C3a~C7a) + one donor (NH, O, S)
        if (uncovered.size == 1 && piBondCount >= 2) {
            val donorId = uncovered.first()
            val donorAtom = atomMap[donorId] ?: return null
            val el = donorAtom.element
            val isValidDonor = (el == "O" || el == "S" || el == "N") &&
                donorAtom.formalCharge == 0 &&
                adjacency[donorId].orEmpty().none { it.second.order == SynthesisBondOrder.DOUBLE }
            if (isValidDonor && cycle.any { it in knownAromaticAtoms }) {
                return AromaticMatch(
                    reason = "Fused 6π-electron 5-membered aromatic heterocycle ($el lone pair)",
                    donors = setOf(donorId)
                )
            }
        }

        return null
    }

    private fun detectNitroNitrogens(
        atoms: List<SynthesisAtom>,
        atomMap: Map<Int, SynthesisAtom>,
        adjacency: Map<Int, List<Pair<Int, SynthesisBond>>>
    ): Set<Int> {
        val result = mutableSetOf<Int>()
        for (atom in atoms) {
            if (atom.element != "N") continue
            val incident = adjacency[atom.id].orEmpty()
            val oxyNeighbors = incident.mapNotNull { (nbId, bond) ->
                val nb = atomMap[nbId]
                if (nb?.element == "O") nb to bond else null
            }
            if (oxyNeighbors.size == 2 && incident.size == 3) {
                val twoDoubles = oxyNeighbors.count { it.second.order == SynthesisBondOrder.DOUBLE } == 2
                val dipolar = atom.formalCharge == 1 &&
                    oxyNeighbors.count { it.second.order == SynthesisBondOrder.DOUBLE } == 1 &&
                    oxyNeighbors.count { it.second.order == SynthesisBondOrder.SINGLE && it.first.formalCharge == -1 } == 1
                val singleChargeDipolar = atom.formalCharge == 1 &&
                    oxyNeighbors.any { it.second.order == SynthesisBondOrder.DOUBLE }
                if (twoDoubles || dipolar || singleChargeDipolar) {
                    result.add(atom.id)
                }
            }
        }
        return result
    }

    private fun isAmideOrEsterOrEnoneHeteroatom(
        atom: SynthesisAtom,
        incident: List<Pair<Int, SynthesisBond>>,
        atomMap: Map<Int, SynthesisAtom>,
        adjacency: Map<Int, List<Pair<Int, SynthesisBond>>>
    ): Boolean {
        if (atom.element != "N" && atom.element != "O") return false
        if (incident.any { it.second.order != SynthesisBondOrder.SINGLE && it.second.order != SynthesisBondOrder.WEDGE_UP && it.second.order != SynthesisBondOrder.WEDGE_DOWN }) {
            return false
        }
        // Conjugated into a carbonyl C=O (amide N, ester O, carboxylic acid O)
        return incident.any { (nbId, _) ->
            val nb = atomMap[nbId] ?: return@any false
            nb.element == "C" && adjacency[nbId].orEmpty().any { (n2Id, b2) ->
                n2Id != atom.id &&
                    b2.order == SynthesisBondOrder.DOUBLE &&
                    atomMap[n2Id]?.element == "O"
            }
        }
    }

    private fun computeImplicitHydrogens(
        element: String,
        formalCharge: Int,
        effectiveBondOrderSum: Double,
        isNitroNitrogen: Boolean,
        isLonePairDonor: Boolean
    ): Int {
        if (element == "H") return 0
        if (isNitroNitrogen) return 0
        val roundedSum = ceil(effectiveBondOrderSum - 1e-6).toInt()
        val normalValence = when (element) {
            "C", "Si" -> 4
            "N" -> 3
            "P" -> if (roundedSum > 3) 5 else 3
            "B" -> 3
            "O" -> 2
            "S" -> when {
                roundedSum > 4 -> 6
                roundedSum > 2 -> 4
                else -> 2
            }
            "F", "Cl", "Br", "I" -> 1
            "Li", "Na", "K", "Mg", "Ca", "Al", "Fe", "Cu", "Zn", "Pd", "Ag", "Pt", "Sn" -> return 0
            else -> return 0
        }
        val adjustedValence = when (element) {
            "C", "Si" -> (normalValence - abs(formalCharge)).coerceAtLeast(0)
            "N", "O", "S", "P" -> (normalValence + formalCharge).coerceAtLeast(0)
            "B" -> (normalValence - formalCharge).coerceAtLeast(0)
            "F", "Cl", "Br", "I" -> (normalValence + formalCharge).coerceAtLeast(0)
            else -> normalValence
        }
        if (isLonePairDonor && (element == "O" || element == "S") && roundedSum >= 2) {
            return 0
        }
        return (adjustedValence - roundedSum).coerceAtLeast(0)
    }

    private fun checkValence(
        atom: SynthesisAtom,
        bondOrderSum: Double,
        isNitroN: Boolean,
        isNitroO: Boolean,
        isAromatic: Boolean,
        isDonor: Boolean
    ): ValenceWarning? {
        if (isNitroN || isNitroO || isDonor) return null
        val rounded = ceil(bondOrderSum - 1e-6).toInt()
        val el = atom.element
        val name = ELEMENT_NAMES[el] ?: el
        val sumDisplay = if (bondOrderSum % 1.0 == 0.0) {
            bondOrderSum.toInt().toString()
        } else {
            "%.1f".format(bondOrderSum)
        }

        val maxAllowed = when (el) {
            "C", "Si" -> (4 - abs(atom.formalCharge)).coerceAtLeast(0)
            "N" -> 3 + atom.formalCharge
            "O" -> 2 + atom.formalCharge
            "P" -> 5 + atom.formalCharge.coerceAtLeast(0)
            "S" -> 6 + atom.formalCharge.coerceAtLeast(0)
            "B" -> if (atom.formalCharge < 0) 4 else 3
            "H" -> 1
            in HALOGENS -> if (atom.formalCharge > 0) 2 else 1
            else -> return null
        }

        // Neutral aromatic atoms in fused rings have effective valence 4 (C) or 3 (N)
        if (isAromatic && el == "C" && rounded <= 4 && atom.formalCharge == 0) return null
        if (isAromatic && el == "N" && rounded <= 3 && atom.formalCharge == 0) return null

        if (rounded > maxAllowed) {
            val expectedText = when (el) {
                "C" -> if (atom.formalCharge == 0) "4" else "$maxAllowed"
                "N" -> if (atom.formalCharge == 0) "3 (or 5 in -NO₂)" else "$maxAllowed"
                "O" -> if (atom.formalCharge == 0) "2" else "$maxAllowed"
                "S" -> "2, 4, or 6"
                "P" -> "3 or 5"
                in HALOGENS -> "1"
                else -> "$maxAllowed"
            }
            val msg = when {
                el == "C" -> "$name #${atom.id} has $sumDisplay bonds — check drawing in MolSketch"
                el == "O" && atom.formalCharge == 0 -> "$name #${atom.id} has $sumDisplay bonds (neutral O normally has 2)"
                el in HALOGENS -> "$name #${atom.id} has $sumDisplay bonds (halogens normally have 1)"
                else -> "$name #${atom.id} has $sumDisplay bonds (expected ≤ $expectedText)"
            }
            return ValenceWarning(
                atomId = atom.id,
                element = el,
                observedBondOrderSum = bondOrderSum,
                expectedValence = expectedText,
                message = msg,
                severity = WarningSeverity.WARNING
            )
        }
        return null
    }

    private fun computeFormulaAndMass(atoms: List<PerceivedAtom>): Pair<String, Double> {
        val counts = mutableMapOf<String, Int>()
        var totalH = 0
        var mass = 0.0

        for (atom in atoms) {
            val el = atom.element
            if (el == "H") {
                totalH += 1
            } else {
                counts[el] = (counts[el] ?: 0) + 1
                totalH += atom.implicitHydrogens
                mass += ATOMIC_WEIGHTS[el] ?: 0.0
            }
        }
        if (totalH > 0) {
            counts["H"] = totalH
            mass += totalH * (ATOMIC_WEIGHTS["H"] ?: 1.008)
        }

        val ordered = buildList {
            if ("C" in counts) {
                add("C" to counts.getValue("C"))
                if ("H" in counts) add("H" to counts.getValue("H"))
                counts.keys
                    .filter { it != "C" && it != "H" }
                    .sorted()
                    .forEach { add(it to counts.getValue(it)) }
            } else {
                counts.keys
                    .sorted()
                    .forEach { add(it to counts.getValue(it)) }
            }
        }

        val formula = ordered.joinToString("") { (el, count) ->
            if (count == 1) el else el + count.toString().map { SUBSCRIPTS[it] ?: it }.joinToString("")
        }
        return formula to mass
    }
}
