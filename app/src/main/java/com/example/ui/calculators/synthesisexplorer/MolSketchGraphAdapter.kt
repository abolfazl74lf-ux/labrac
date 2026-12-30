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
                element = MolecularPerceptionEngine.normalizeElementSymbol(a.element),
                x = a.position.x,
                y = a.position.y,
                formalCharge = a.charge,
                showExplicitCarbon = a.showExplicitCarbon
            )
        }
        val bonds = graph.bonds
            .filter { it.type != BondType.HYDROGEN } // Skip H-bond annotations in covalent graph
            .filter { it.atom1Id != it.atom2Id }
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
                element = MolecularPerceptionEngine.normalizeElementSymbol(a.element),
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
     * Pure-Kotlin enrichment pass powered by [MolecularPerceptionEngine].
     * Preserves all fragments, normalizes element symbols, computes SSSR rings (3..8),
     * true Hückel aromaticity (explicit, Kekulé, 5-membered heterocycles, fused rings),
     * implicit hydrogens, hybridization, valence warnings, Hill formula, and molar mass.
     */
    fun enrichProperties(molecule: SynthesisMolecule): SynthesisMolecule {
        val normalizedAtoms = molecule.atoms.map { a ->
            a.copy(element = MolecularPerceptionEngine.normalizeElementSymbol(a.element))
        }
        val baseMolecule = molecule.copy(atoms = normalizedAtoms)
        val perceived = MolecularPerceptionEngine.perceive(baseMolecule)
        val aromaticRings = perceived.aromaticRings
        val aromaticRingIdSet = aromaticRings.map { it.id }.toSet()

        val props = perceived.atoms.associate { pa ->
            pa.atomId to AtomProperties(
                atomId = pa.atomId,
                degree = pa.heavyNeighborCount,
                bondOrderSum = pa.bondOrderSum,
                implicitHydrogens = pa.implicitHydrogens,
                isInAromaticRing = pa.isAromatic,
                aromaticRingIds = pa.ringIds.filter { it in aromaticRingIdSet }.sorted(),
                hybridization = pa.hybridization,
                neighborAtomIds = pa.neighborAtomIds
            )
        }

        return baseMolecule.copy(
            atomProperties = props,
            aromaticRings = aromaticRings.map { it.atomIds },
            perception = perceived
        )
    }

    /** Computes median/average covalent bond length in the molecule for clean layout coordinates. */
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
