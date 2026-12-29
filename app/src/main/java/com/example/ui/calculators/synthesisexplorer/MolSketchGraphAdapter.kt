package com.example.ui.calculators.synthesisexplorer

import androidx.compose.ui.geometry.Offset
import com.example.ui.calculators.structure.Atom
import com.example.ui.calculators.structure.Bond
import com.example.ui.calculators.structure.BondType
import com.example.ui.calculators.structure.MoleculeGraphState
import com.example.ui.calculators.structure.SavedProject
import com.example.ui.calculators.structure.deserializeGraph
import com.example.ui.calculators.structure.serializeGraph
import kotlin.math.hypot

/**
 * Non-invasive bidirectional adapter converting between MolSketch's existing
 * [MoleculeGraphState] / [SavedProject] structures and immutable [SynthesisMolecule]
 * graphs enriched with aromaticity, implicit hydrogens, hybridization, and neighbor metadata.
 */
object MolSketchGraphAdapter {

    fun fromMolSketch(graph: MoleculeGraphState, title: String = ""): SynthesisMolecule {
        val atoms = graph.atoms.map { a ->
            SynthesisAtom(
                id = a.id,
                element = a.element.trim(),
                x = a.position.x,
                y = a.position.y,
                formalCharge = a.charge,
                showExplicitCarbon = a.showExplicitCarbon
            )
        }
        val bonds = graph.bonds
            .filter { it.type != BondType.HYDROGEN } // Skip H-bond annotations in covalent graph
            .map { b ->
                SynthesisBond(
                    id = b.id,
                    atom1Id = b.atom1Id,
                    atom2Id = b.atom2Id,
                    order = when (b.type) {
                        BondType.SINGLE -> SynthesisBondOrder.SINGLE
                        BondType.DOUBLE -> SynthesisBondOrder.DOUBLE
                        BondType.TRIPLE -> SynthesisBondOrder.TRIPLE
                        BondType.WEDGE_UP -> SynthesisBondOrder.WEDGE_UP
                        BondType.WEDGE_DOWN -> SynthesisBondOrder.WEDGE_DOWN
                        BondType.DELOCALIZED -> SynthesisBondOrder.AROMATIC
                        BondType.HYDROGEN -> SynthesisBondOrder.SINGLE
                    },
                    flipDoubleBond = b.flipDoubleBond
                )
            }
        return enrichProperties(SynthesisMolecule(atoms = atoms, bonds = bonds, title = title))
    }

    fun toMolSketch(molecule: SynthesisMolecule): MoleculeGraphState {
        val atoms = molecule.atoms.map { a ->
            Atom(
                id = a.id,
                element = a.element,
                position = Offset(a.x, a.y),
                showExplicitCarbon = a.showExplicitCarbon,
                charge = a.formalCharge
            )
        }
        val bonds = molecule.bonds.map { b ->
            Bond(
                id = b.id,
                atom1Id = b.atom1Id,
                atom2Id = b.atom2Id,
                type = when (b.order) {
                    SynthesisBondOrder.SINGLE -> BondType.SINGLE
                    SynthesisBondOrder.DOUBLE -> BondType.DOUBLE
                    SynthesisBondOrder.TRIPLE -> BondType.TRIPLE
                    SynthesisBondOrder.AROMATIC -> BondType.DELOCALIZED
                    SynthesisBondOrder.WEDGE_UP -> BondType.WEDGE_UP
                    SynthesisBondOrder.WEDGE_DOWN -> BondType.WEDGE_DOWN
                },
                flipDoubleBond = b.flipDoubleBond
            )
        }
        val nextAtom = (atoms.maxOfOrNull { it.id } ?: 0) + 1
        val nextBond = (bonds.maxOfOrNull { it.id } ?: 0) + 1
        return MoleculeGraphState(
            atoms = atoms,
            bonds = bonds,
            nextAtomId = nextAtom,
            nextBondId = nextBond
        )
    }

    fun fromSavedProject(project: SavedProject): SynthesisMolecule {
        val graph = deserializeGraph(project.jsonGraph)
        return fromMolSketch(graph, title = project.name)
    }

    fun toSavedProject(
        molecule: SynthesisMolecule,
        id: String,
        name: String = molecule.title.ifBlank { "Synthesized Structure" },
        timestamp: Long = System.currentTimeMillis()
    ): SavedProject {
        val graph = toMolSketch(molecule)
        return SavedProject(
            id = id,
            name = name,
            jsonGraph = serializeGraph(graph),
            timestamp = timestamp
        )
    }

    /**
     * Pure-Kotlin enrichment pass computing aromatic 6-rings (supports both Kekulé
     * alternating double/single bonds AND delocalized aromatic bonds), degree,
     * bond-order sum, implicit hydrogens, hybridization, and neighbors.
     */
    fun enrichProperties(molecule: SynthesisMolecule): SynthesisMolecule {
        val atomMap = molecule.atoms.associateBy { it.id }
        val adjacency = mutableMapOf<Int, MutableList<Pair<Int, SynthesisBond>>>()
        molecule.atoms.forEach { adjacency[it.id] = mutableListOf() }
        molecule.bonds.forEach { bond ->
            if (bond.atom1Id in atomMap && bond.atom2Id in atomMap && bond.atom1Id != bond.atom2Id) {
                adjacency[bond.atom1Id]?.add(bond.atom2Id to bond)
                adjacency[bond.atom2Id]?.add(bond.atom1Id to bond)
            }
        }

        val aromaticRings = detectAromaticSixRings(molecule, adjacency)
        val atomToRings = mutableMapOf<Int, MutableList<Int>>()
        aromaticRings.forEachIndexed { ringIdx, ringAtoms ->
            ringAtoms.forEach { atomId ->
                atomToRings.getOrPut(atomId) { mutableListOf() }.add(ringIdx)
            }
        }

        val props = mutableMapOf<Int, AtomProperties>()
        for (atom in molecule.atoms) {
            val incident = adjacency[atom.id].orEmpty()
            val explicitHCount = incident.count { atomMap[it.first]?.element == "H" }
            val heavyNeighbors = incident.filter { atomMap[it.first]?.element != "H" }
            val ringIds = atomToRings[atom.id].orEmpty()
            val isAromatic = ringIds.isNotEmpty()

            // For aromatic atoms, Kekulé bond sum in a ring is 1.5 + 1.5 = 3.0 plus exocyclic bonds
            val rawBondSum = incident.sumOf { (nbId, bond) ->
                val bothInSameAromaticRing = isAromatic &&
                    atomToRings[nbId]?.any { it in ringIds } == true
                if (bothInSameAromaticRing) 1.5 else bond.order.numericOrder()
            }

            // Double-bond count excluding intra-ring aromatic pairs
            val nonAromaticDoubleCount = incident.count { (nbId, bond) ->
                val sameRing = isAromatic && atomToRings[nbId]?.any { it in ringIds } == true
                !sameRing && bond.order == SynthesisBondOrder.DOUBLE
            }
            val tripleCount = incident.count { it.second.order == SynthesisBondOrder.TRIPLE }

            val implicitH = computeImplicitHydrogens(
                element = atom.element,
                formalCharge = atom.formalCharge,
                bondOrderSum = rawBondSum,
                explicitHCount = explicitHCount
            )

            val hybridization = when {
                tripleCount >= 1 || nonAromaticDoubleCount >= 2 -> Hybridization.SP
                isAromatic || nonAromaticDoubleCount >= 1 -> Hybridization.SP2
                else -> Hybridization.SP3
            }

            props[atom.id] = AtomProperties(
                atomId = atom.id,
                degree = heavyNeighbors.size,
                bondOrderSum = rawBondSum,
                implicitHydrogens = implicitH,
                isInAromaticRing = isAromatic,
                aromaticRingIds = ringIds,
                hybridization = hybridization,
                neighborAtomIds = incident.map { it.first }
            )
        }

        return molecule.copy(
            atomProperties = props,
            aromaticRings = aromaticRings
        )
    }

    private fun computeImplicitHydrogens(
        element: String,
        formalCharge: Int,
        bondOrderSum: Double,
        explicitHCount: Int
    ): Int {
        if (element == "H") return 0
        val roundedSum = kotlin.math.ceil(bondOrderSum - 1e-6).toInt()
        val normalValence = when (element) {
            "C" -> 4
            "Si" -> 4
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
            else -> return 0
        }
        val adjustedValence = when (element) {
            "C" -> (normalValence - kotlin.math.abs(formalCharge)).coerceAtLeast(0)
            "N", "O", "S", "P" -> (normalValence + formalCharge).coerceAtLeast(0)
            else -> normalValence
        }
        // Only subtract bonds that aren't already explicit H if someone drew explicit H
        val needed = adjustedValence - roundedSum
        return needed.coerceAtLeast(0)
    }

    /**
     * Finds unique aromatic 6-membered rings using DFS cycle finding (deduped by sorted atom set).
     * Accepts rings whose 6 bonds are either all AROMATIC, or alternating DOUBLE/SINGLE (Kekulé),
     * or contain >= 2 DOUBLE bonds + 6 sp2 carbons/heteroatoms (handles fused polyaromatics cleanly).
     */
    private fun detectAromaticSixRings(
        molecule: SynthesisMolecule,
        adjacency: Map<Int, List<Pair<Int, SynthesisBond>>>
    ): List<List<Int>> {
        val atomMap = molecule.atoms.associateBy { it.id }
        val allowedAromaticElements = setOf("C", "N", "O", "S")
        val candidateIds = molecule.atoms
            .filter { it.element in allowedAromaticElements && (adjacency[it.id]?.size ?: 0) >= 2 }
            .map { it.id }
            .sorted()

        val foundKeys = mutableSetOf<Set<Int>>()
        val rings = mutableListOf<List<Int>>()

        fun isSixCycleAromatic(cycle: List<Int>): Boolean {
            if (cycle.size != 6) return false
            val bonds = (0 until 6).mapNotNull { i ->
                val a = cycle[i]
                val b = cycle[(i + 1) % 6]
                adjacency[a]?.firstOrNull { it.first == b }?.second
            }
            if (bonds.size != 6) return false
            if (bonds.all { it.order == SynthesisBondOrder.AROMATIC }) return true

            val doublePositions = bonds.mapIndexedNotNull { idx, b ->
                if (b.order == SynthesisBondOrder.DOUBLE) idx else null
            }
            val singleOrAromaticCount = bonds.count {
                it.order == SynthesisBondOrder.SINGLE || it.order == SynthesisBondOrder.AROMATIC
            }
            // Classic Kekulé benzene: 3 alternating double bonds
            if (doublePositions.size == 3 && singleOrAromaticCount == 3) {
                val patternA = doublePositions == listOf(0, 2, 4)
                val patternB = doublePositions == listOf(1, 3, 5)
                if (patternA || patternB) return true
            }
            // Fused aromatic ring sharing a double bond (e.g., naphthalene second ring: 2 double bonds + all atoms C/N with no triple bonds)
            if (bonds.all { it.order == SynthesisBondOrder.DOUBLE || it.order == SynthesisBondOrder.SINGLE || it.order == SynthesisBondOrder.AROMATIC }) {
                val aromaticBondCount = bonds.count { it.order == SynthesisBondOrder.AROMATIC }
                if (aromaticBondCount >= 3 && doublePositions.size >= 1) return true
                if (doublePositions.size == 2 &&
                    cycle.all { atomMap[it]?.element == "C" } &&
                    cycle.count { id -> adjacency[id].orEmpty().any { it.second.order == SynthesisBondOrder.DOUBLE } } == 6
                ) {
                    return true
                }
            }
            return false
        }

        fun dfs(start: Int, current: Int, path: MutableList<Int>, visited: MutableSet<Int>) {
            val neighbors = adjacency[current].orEmpty()
            for ((nextId, _) in neighbors) {
                if (nextId < start) continue
                if (nextId == start && path.size == 6) {
                    val key = path.toSet()
                    if (key !in foundKeys && isSixCycleAromatic(path)) {
                        foundKeys.add(key)
                        rings.add(path.toList())
                    }
                } else if (path.size < 6 && nextId !in visited && atomMap[nextId]?.element in allowedAromaticElements) {
                    visited.add(nextId)
                    path.add(nextId)
                    dfs(start, nextId, path, visited)
                    path.removeAt(path.lastIndex)
                    visited.remove(nextId)
                }
            }
        }

        for (start in candidateIds) {
            val path = mutableListOf(start)
            val visited = mutableSetOf(start)
            dfs(start, start, path, visited)
        }

        return rings
    }

    /** Computes median/average covalent bond length in the molecule for clean mutation coordinates. */
    fun averageBondLength(molecule: SynthesisMolecule, fallback: Float = 60f): Float {
        val atomMap = molecule.atoms.associateBy { it.id }
        val lengths = molecule.bonds.mapNotNull { bond ->
            val a1 = atomMap[bond.atom1Id] ?: return@mapNotNull null
            val a2 = atomMap[bond.atom2Id] ?: return@mapNotNull null
            val d = hypot((a2.x - a1.x).toDouble(), (a2.y - a1.y).toDouble()).toFloat()
            if (d.isFinite() && d > 5f) d else null
        }
        return if (lengths.isEmpty()) fallback else lengths.average().toFloat()
    }
}
