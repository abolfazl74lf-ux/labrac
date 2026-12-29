package com.example.ui.calculators.synthesisexplorer

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * Pure-Kotlin 2D Molecular Graph Mutator.
 * Applies any [SiteReactionOption] cleanly onto an immutable [SynthesisMolecule],
 * computing non-overlapping outward 2D bond vectors using the widest open angular sector
 * and guaranteeing zero NaN/Infinity coordinates.
 */
object GraphMutatorEngine {

    fun applyOption(
        rawMolecule: SynthesisMolecule,
        selectedSite: ReactiveSite,
        option: SiteReactionOption
    ): SynthesisMolecule {
        val molecule = if (rawMolecule.atomProperties.isEmpty()) {
            MolSketchGraphAdapter.enrichProperties(rawMolecule)
        } else {
            rawMolecule
        }
        val bondLen = MolSketchGraphAdapter.averageBondLength(molecule, fallback = 60f)
        val atoms = molecule.atoms.toMutableList()
        val bonds = molecule.bonds.toMutableList()

        var nextAtomId = (atoms.maxOfOrNull { it.id } ?: 0) + 1
        var nextBondId = (bonds.maxOfOrNull { it.id } ?: 0) + 1

        fun addAtom(element: String, x: Float, y: Float, charge: Int = 0): SynthesisAtom {
            val safeX = if (x.isFinite()) x else 0f
            val safeY = if (y.isFinite()) y else 0f
            val atom = SynthesisAtom(id = nextAtomId++, element = element, x = safeX, y = safeY, formalCharge = charge)
            atoms.add(atom)
            return atom
        }

        fun addBond(a1: Int, a2: Int, order: SynthesisBondOrder = SynthesisBondOrder.SINGLE) {
            if (a1 == a2) return
            if (bonds.any { it.connects(a1, a2) }) return
            bonds.add(SynthesisBond(id = nextBondId++, atom1Id = a1, atom2Id = a2, order = order))
        }

        fun currentMolecule(): SynthesisMolecule = SynthesisMolecule(atoms, bonds, molecule.title)

        fun attachSubstituent(anchorId: Int, key: String) {
            val anchor = atoms.firstOrNull { it.id == anchorId } ?: return
            val dir = bestOutwardAngle(anchor.id, atoms, bonds)
            fun pt(dist: Float, angle: Double): Pair<Float, Float> =
                (anchor.x + dist * cos(angle).toFloat()) to (anchor.y + dist * sin(angle).toFloat())

            when (key.uppercase()) {
                "BR", "CL", "I", "F" -> {
                    val sym = when (key.uppercase()) {
                        "BR" -> "Br"
                        "CL" -> "Cl"
                        else -> key.uppercase()
                    }
                    val (x, y) = pt(bondLen, dir)
                    val hal = addAtom(sym, x, y)
                    addBond(anchor.id, hal.id, SynthesisBondOrder.SINGLE)
                }
                "OH" -> {
                    val (x, y) = pt(bondLen, dir)
                    val o = addAtom("O", x, y)
                    addBond(anchor.id, o.id, SynthesisBondOrder.SINGLE)
                }
                "NH2" -> {
                    val (x, y) = pt(bondLen, dir)
                    val n = addAtom("N", x, y)
                    addBond(anchor.id, n.id, SynthesisBondOrder.SINGLE)
                }
                "CH3" -> {
                    val (x, y) = pt(bondLen, dir)
                    val c = addAtom("C", x, y)
                    addBond(anchor.id, c.id, SynthesisBondOrder.SINGLE)
                }
                "OCH3" -> {
                    val (ox, oy) = pt(bondLen, dir)
                    val o = addAtom("O", ox, oy)
                    addBond(anchor.id, o.id, SynthesisBondOrder.SINGLE)
                    val cx = ox + bondLen * 0.9f * cos(dir + PI / 6.0).toFloat()
                    val cy = oy + bondLen * 0.9f * sin(dir + PI / 6.0).toFloat()
                    val c = addAtom("C", cx, cy)
                    addBond(o.id, c.id, SynthesisBondOrder.SINGLE)
                }
                "NO2" -> {
                    val (nx, ny) = pt(bondLen, dir)
                    val n = addAtom("N", nx, ny, charge = 1)
                    addBond(anchor.id, n.id, SynthesisBondOrder.SINGLE)
                    val a1 = dir + PI / 3.0
                    val a2 = dir - PI / 3.0
                    val o1 = addAtom("O", nx + bondLen * 0.92f * cos(a1).toFloat(), ny + bondLen * 0.92f * sin(a1).toFloat())
                    val o2 = addAtom("O", nx + bondLen * 0.92f * cos(a2).toFloat(), ny + bondLen * 0.92f * sin(a2).toFloat(), charge = -1)
                    addBond(n.id, o1.id, SynthesisBondOrder.DOUBLE)
                    addBond(n.id, o2.id, SynthesisBondOrder.SINGLE)
                }
                "CN" -> {
                    val (cx, cy) = pt(bondLen, dir)
                    val c = addAtom("C", cx, cy)
                    addBond(anchor.id, c.id, SynthesisBondOrder.SINGLE)
                    val n = addAtom("N", cx + bondLen * cos(dir).toFloat(), cy + bondLen * sin(dir).toFloat())
                    addBond(c.id, n.id, SynthesisBondOrder.TRIPLE)
                }
                "CHO" -> {
                    val (cx, cy) = pt(bondLen, dir)
                    val c = addAtom("C", cx, cy)
                    addBond(anchor.id, c.id, SynthesisBondOrder.SINGLE)
                    val oAngle = dir + PI / 3.0
                    val o = addAtom("O", cx + bondLen * 0.92f * cos(oAngle).toFloat(), cy + bondLen * 0.92f * sin(oAngle).toFloat())
                    addBond(c.id, o.id, SynthesisBondOrder.DOUBLE)
                }
                "COCH3" -> {
                    val (cx, cy) = pt(bondLen, dir)
                    val c = addAtom("C", cx, cy)
                    addBond(anchor.id, c.id, SynthesisBondOrder.SINGLE)
                    val oAngle = dir + PI / 3.0
                    val meAngle = dir - PI / 3.0
                    val o = addAtom("O", cx + bondLen * 0.92f * cos(oAngle).toFloat(), cy + bondLen * 0.92f * sin(oAngle).toFloat())
                    val me = addAtom("C", cx + bondLen * 0.95f * cos(meAngle).toFloat(), cy + bondLen * 0.95f * sin(meAngle).toFloat())
                    addBond(c.id, o.id, SynthesisBondOrder.DOUBLE)
                    addBond(c.id, me.id, SynthesisBondOrder.SINGLE)
                }
                "COOH" -> {
                    val (cx, cy) = pt(bondLen, dir)
                    val c = addAtom("C", cx, cy)
                    addBond(anchor.id, c.id, SynthesisBondOrder.SINGLE)
                    val o1 = addAtom("O", cx + bondLen * 0.92f * cos(dir + PI / 3.0).toFloat(), cy + bondLen * 0.92f * sin(dir + PI / 3.0).toFloat())
                    val o2 = addAtom("O", cx + bondLen * 0.92f * cos(dir - PI / 3.0).toFloat(), cy + bondLen * 0.92f * sin(dir - PI / 3.0).toFloat())
                    addBond(c.id, o1.id, SynthesisBondOrder.DOUBLE)
                    addBond(c.id, o2.id, SynthesisBondOrder.SINGLE)
                }
                "SO3H" -> {
                    val (sx, sy) = pt(bondLen, dir)
                    val s = addAtom("S", sx, sy)
                    addBond(anchor.id, s.id, SynthesisBondOrder.SINGLE)
                    val o1 = addAtom("O", sx + bondLen * 0.9f * cos(dir + PI / 2.2).toFloat(), sy + bondLen * 0.9f * sin(dir + PI / 2.2).toFloat())
                    val o2 = addAtom("O", sx + bondLen * 0.9f * cos(dir - PI / 2.2).toFloat(), sy + bondLen * 0.9f * sin(dir - PI / 2.2).toFloat())
                    val o3 = addAtom("O", sx + bondLen * 0.92f * cos(dir).toFloat(), sy + bondLen * 0.92f * sin(dir).toFloat())
                    addBond(s.id, o1.id, SynthesisBondOrder.DOUBLE)
                    addBond(s.id, o2.id, SynthesisBondOrder.DOUBLE)
                    addBond(s.id, o3.id, SynthesisBondOrder.SINGLE)
                }
                else -> {
                    val (x, y) = pt(bondLen, dir)
                    val atom = addAtom(key, x, y)
                    addBond(anchor.id, atom.id, SynthesisBondOrder.SINGLE)
                }
            }
        }

        fun removeBranchStartingAt(rootId: Int, keepAtomId: Int) {
            val toRemove = mutableSetOf<Int>()
            val queue = ArrayDeque<Int>()
            queue.add(rootId)
            while (queue.isNotEmpty()) {
                val cur = queue.removeFirst()
                if (cur == keepAtomId || cur in toRemove) continue
                toRemove.add(cur)
                for (b in bonds) {
                    val nb = b.otherAtom(cur) ?: continue
                    if (nb != keepAtomId && nb !in toRemove) queue.add(nb)
                }
            }
            atoms.removeAll { it.id in toRemove }
            bonds.removeAll { it.atom1Id in toRemove || it.atom2Id in toRemove }
        }

        when (val spec = option.mutationSpec) {
            is MutationSpec.AttachSubstituent -> {
                attachSubstituent(selectedSite.primaryAtomId, spec.key)
            }

            is MutationSpec.SwapTerminalAtom -> {
                val targetIdx = atoms.indexOfFirst { it.id in selectedSite.atomIds && it.element in spec.oldElements }
                if (targetIdx >= 0) {
                    val old = atoms[targetIdx]
                    atoms[targetIdx] = old.copy(element = spec.newElement, formalCharge = 0)
                }
            }

            is MutationSpec.ChangeBondOrder -> {
                val bId = selectedSite.bondIds.firstOrNull()
                if (bId != null) {
                    val bIdx = bonds.indexOfFirst { it.id == bId }
                    if (bIdx >= 0) {
                        bonds[bIdx] = bonds[bIdx].copy(order = spec.newOrder)
                    }
                }
            }

            MutationSpec.OxidizePrimaryAlcoholToAcid -> {
                val cId = selectedSite.atomIds.firstOrNull { id -> atoms.firstOrNull { it.id == id }?.element == "C" }
                    ?: selectedSite.primaryAtomId
                val oId = selectedSite.atomIds.firstOrNull { id -> atoms.firstOrNull { it.id == id }?.element == "O" }
                if (oId != null) {
                    // Upgrade existing C-O to C=O if aldehyde/alcohol, then attach -OH if not already carboxylic acid
                    val existingDoubleO = bonds.any { b ->
                        b.order == SynthesisBondOrder.DOUBLE &&
                            (b.atom1Id == cId || b.atom2Id == cId) &&
                            atoms.firstOrNull { it.id == b.otherAtom(cId) }?.element == "O"
                    }
                    if (!existingDoubleO) {
                        val bIdx = bonds.indexOfFirst { it.connects(cId, oId) }
                        if (bIdx >= 0) bonds[bIdx] = bonds[bIdx].copy(order = SynthesisBondOrder.DOUBLE)
                    }
                    attachSubstituent(cId, "OH")
                }
            }

            MutationSpec.OxidizeBenzylicToAcid -> {
                val benzylicId = selectedSite.primaryAtomId
                val ringCarbon = molecule.neighborsOf(benzylicId)
                    .firstOrNull { molecule.propertiesOf(it.id)?.isInAromaticRing == true }
                if (ringCarbon != null) {
                    val nonRingBranches = bonds.mapNotNull { it.otherAtom(benzylicId) }
                        .filter { it != ringCarbon.id }
                    nonRingBranches.forEach { branchRoot ->
                        removeBranchStartingAt(branchRoot, benzylicId)
                    }
                    val cAtom = atoms.first { it.id == benzylicId }
                    val dir = atan2((cAtom.y - ringCarbon.y).toDouble(), (cAtom.x - ringCarbon.x).toDouble())
                    val o1 = addAtom("O", cAtom.x + bondLen * 0.92f * cos(dir + PI / 3.0).toFloat(), cAtom.y + bondLen * 0.92f * sin(dir + PI / 3.0).toFloat())
                    val o2 = addAtom("O", cAtom.x + bondLen * 0.92f * cos(dir - PI / 3.0).toFloat(), cAtom.y + bondLen * 0.92f * sin(dir - PI / 3.0).toFloat())
                    addBond(benzylicId, o1.id, SynthesisBondOrder.DOUBLE)
                    addBond(benzylicId, o2.id, SynthesisBondOrder.SINGLE)
                }
            }

            MutationSpec.MethylateHeteroatom -> {
                val hetId = selectedSite.primaryAtomId
                attachSubstituent(hetId, "CH3")
            }

            MutationSpec.AcylateHeteroatom -> {
                val hetId = selectedSite.primaryAtomId
                attachSubstituent(hetId, "COCH3")
            }

            MutationSpec.TriflateHeteroatom -> {
                val hetId = selectedSite.primaryAtomId
                val het = atoms.firstOrNull { it.id == hetId } ?: return molecule
                val dir = bestOutwardAngle(hetId, atoms, bonds)
                val s = addAtom("S", het.x + bondLen * cos(dir).toFloat(), het.y + bondLen * sin(dir).toFloat())
                addBond(hetId, s.id, SynthesisBondOrder.SINGLE)
                val o1 = addAtom("O", s.x + bondLen * 0.85f * cos(dir + PI / 2.2).toFloat(), s.y + bondLen * 0.85f * sin(dir + PI / 2.2).toFloat())
                val o2 = addAtom("O", s.x + bondLen * 0.85f * cos(dir - PI / 2.2).toFloat(), s.y + bondLen * 0.85f * sin(dir - PI / 2.2).toFloat())
                val cf3 = addAtom("C", s.x + bondLen * 0.95f * cos(dir).toFloat(), s.y + bondLen * 0.95f * sin(dir).toFloat())
                addBond(s.id, o1.id, SynthesisBondOrder.DOUBLE)
                addBond(s.id, o2.id, SynthesisBondOrder.DOUBLE)
                addBond(s.id, cf3.id, SynthesisBondOrder.SINGLE)
            }

            MutationSpec.TosylateHeteroatom -> {
                val hetId = selectedSite.primaryAtomId
                val het = atoms.firstOrNull { it.id == hetId } ?: return molecule
                val dir = bestOutwardAngle(hetId, atoms, bonds)
                val s = addAtom("S", het.x + bondLen * cos(dir).toFloat(), het.y + bondLen * sin(dir).toFloat())
                addBond(hetId, s.id, SynthesisBondOrder.SINGLE)
                val o1 = addAtom("O", s.x + bondLen * 0.85f * cos(dir + PI / 2.2).toFloat(), s.y + bondLen * 0.85f * sin(dir + PI / 2.2).toFloat())
                val o2 = addAtom("O", s.x + bondLen * 0.85f * cos(dir - PI / 2.2).toFloat(), s.y + bondLen * 0.85f * sin(dir - PI / 2.2).toFloat())
                addBond(s.id, o1.id, SynthesisBondOrder.DOUBLE)
                addBond(s.id, o2.id, SynthesisBondOrder.DOUBLE)
            }

            MutationSpec.ReduceCarbonylToAlcohol -> {
                val bId = selectedSite.bondIds.firstOrNull { id -> bonds.firstOrNull { it.id == id }?.order == SynthesisBondOrder.DOUBLE }
                if (bId != null) {
                    val bIdx = bonds.indexOfFirst { it.id == bId }
                    if (bIdx >= 0) bonds[bIdx] = bonds[bIdx].copy(order = SynthesisBondOrder.SINGLE)
                }
            }

            MutationSpec.ReduceEsterOrAcidToAlcohol -> {
                val cId = selectedSite.primaryAtomId
                val doubleO = bonds.firstOrNull { b ->
                    b.order == SynthesisBondOrder.DOUBLE &&
                        (b.atom1Id == cId || b.atom2Id == cId) &&
                        atoms.firstOrNull { it.id == b.otherAtom(cId) }?.element == "O"
                }
                if (doubleO != null) {
                    val idx = bonds.indexOfFirst { it.id == doubleO.id }
                    if (idx >= 0) bonds[idx] = bonds[idx].copy(order = SynthesisBondOrder.SINGLE)
                }
                val singleO = bonds.firstOrNull { b ->
                    b.order == SynthesisBondOrder.SINGLE &&
                        b.id != doubleO?.id &&
                        (b.atom1Id == cId || b.atom2Id == cId) &&
                        atoms.firstOrNull { it.id == b.otherAtom(cId) }?.element == "O"
                }
                singleO?.otherAtom(cId)?.let { oId -> removeBranchStartingAt(oId, cId) }
            }

            MutationSpec.ReduceAmideToAmine -> {
                val cId = selectedSite.primaryAtomId
                val doubleO = bonds.firstOrNull { b ->
                    b.order == SynthesisBondOrder.DOUBLE &&
                        (b.atom1Id == cId || b.atom2Id == cId) &&
                        atoms.firstOrNull { it.id == b.otherAtom(cId) }?.element == "O"
                }
                doubleO?.otherAtom(cId)?.let { oId -> removeBranchStartingAt(oId, cId) }
            }

            MutationSpec.ReduceNitroToAmine -> {
                val nId = selectedSite.primaryAtomId
                val oIds = bonds.mapNotNull { b ->
                    val other = b.otherAtom(nId) ?: return@mapNotNull null
                    if (atoms.firstOrNull { it.id == other }?.element == "O") other else null
                }
                atoms.removeAll { it.id in oIds }
                bonds.removeAll { it.atom1Id in oIds || it.atom2Id in oIds }
                val nIdx = atoms.indexOfFirst { it.id == nId }
                if (nIdx >= 0) atoms[nIdx] = atoms[nIdx].copy(formalCharge = 0)
            }

            MutationSpec.ReduceNitrileToAmine -> {
                val bId = selectedSite.bondIds.firstOrNull()
                if (bId != null) {
                    val idx = bonds.indexOfFirst { it.id == bId }
                    if (idx >= 0) bonds[idx] = bonds[idx].copy(order = SynthesisBondOrder.SINGLE)
                }
            }

            is MutationSpec.AddAcrossMultipleBond -> {
                val bId = selectedSite.bondIds.firstOrNull() ?: return molecule
                val bIdx = bonds.indexOfFirst { it.id == bId }
                if (bIdx < 0) return molecule
                val b = bonds[bIdx]
                bonds[bIdx] = b.copy(order = SynthesisBondOrder.SINGLE)
                if (spec.element1 != "H") attachSubstituent(b.atom1Id, spec.element1)
                if (spec.element2 != "H") attachSubstituent(b.atom2Id, spec.element2)
            }

            MutationSpec.EpoxidizeAlkene -> {
                val bId = selectedSite.bondIds.firstOrNull() ?: return molecule
                val bIdx = bonds.indexOfFirst { it.id == bId }
                if (bIdx < 0) return molecule
                val b = bonds[bIdx]
                val a1 = atoms.firstOrNull { it.id == b.atom1Id } ?: return molecule
                val a2 = atoms.firstOrNull { it.id == b.atom2Id } ?: return molecule
                bonds[bIdx] = b.copy(order = SynthesisBondOrder.SINGLE)
                val mx = (a1.x + a2.x) / 2f
                val my = (a1.y + a2.y) / 2f
                val dx = a2.x - a1.x
                val dy = a2.y - a1.y
                val len = kotlin.math.hypot(dx.toDouble(), dy.toDouble()).toFloat().coerceAtLeast(1f)
                val nx = -dy / len
                val ny = dx / len
                val h = bondLen * 0.866f
                val o = addAtom("O", mx + nx * h, my + ny * h)
                addBond(a1.id, o.id, SynthesisBondOrder.SINGLE)
                addBond(a2.id, o.id, SynthesisBondOrder.SINGLE)
            }

            MutationSpec.DehydrateAlcoholToAlkene -> {
                val oId = selectedSite.primaryAtomId
                val cId = selectedSite.atomIds.firstOrNull { it != oId } ?: return molecule
                val betaC = molecule.neighborsOf(cId).firstOrNull { it.element == "C" && it.id != oId }
                removeBranchStartingAt(oId, cId)
                if (betaC != null) {
                    val bIdx = bonds.indexOfFirst { it.connects(cId, betaC.id) }
                    if (bIdx >= 0) bonds[bIdx] = bonds[bIdx].copy(order = SynthesisBondOrder.DOUBLE)
                }
            }

            MutationSpec.ConvertCarbonylToOximeOrImine -> {
                val oId = selectedSite.atomIds.firstOrNull { id -> atoms.firstOrNull { it.id == id }?.element == "O" }
                if (oId != null) {
                    val idx = atoms.indexOfFirst { it.id == oId }
                    if (idx >= 0) atoms[idx] = atoms[idx].copy(element = "N")
                    attachSubstituent(oId, "OH")
                }
            }

            MutationSpec.ReplaceCarbonylWithAlkene -> {
                val oId = selectedSite.atomIds.firstOrNull { id -> atoms.firstOrNull { it.id == id }?.element == "O" }
                if (oId != null) {
                    val idx = atoms.indexOfFirst { it.id == oId }
                    if (idx >= 0) atoms[idx] = atoms[idx].copy(element = "C")
                }
            }

            MutationSpec.HydrolyzeToCarboxylicAcid -> {
                val cId = selectedSite.primaryAtomId
                val leavingAtom = selectedSite.atomIds.firstOrNull { id ->
                    val el = atoms.firstOrNull { it.id == id }?.element
                    id != cId && (el == "Cl" || el == "Br" || el == "N")
                }
                if (leavingAtom != null) {
                    val idx = atoms.indexOfFirst { it.id == leavingAtom }
                    if (idx >= 0) {
                        val bIdx = bonds.indexOfFirst { it.connects(cId, leavingAtom) }
                        if (bIdx >= 0) bonds[bIdx] = bonds[bIdx].copy(order = SynthesisBondOrder.SINGLE)
                        // Remove substituents attached to leaving heteroatom
                        val subBranches = bonds.mapNotNull { it.otherAtom(leavingAtom) }.filter { it != cId }
                        subBranches.forEach { removeBranchStartingAt(it, leavingAtom) }
                        atoms[idx] = atoms[idx].copy(element = "O")
                    }
                } else {
                    val singleO = bonds.firstOrNull { b ->
                        b.order == SynthesisBondOrder.SINGLE &&
                            (b.atom1Id == cId || b.atom2Id == cId) &&
                            atoms.firstOrNull { it.id == b.otherAtom(cId) }?.element == "O"
                    }?.otherAtom(cId)
                    if (singleO != null) {
                        val subBranches = bonds.mapNotNull { it.otherAtom(singleO) }.filter { it != cId }
                        subBranches.forEach { removeBranchStartingAt(it, singleO) }
                    }
                }
            }

            MutationSpec.EsterifyCarboxylicAcid -> {
                val cId = selectedSite.primaryAtomId
                val singleO = bonds.firstOrNull { b ->
                    b.order == SynthesisBondOrder.SINGLE &&
                        (b.atom1Id == cId || b.atom2Id == cId) &&
                        atoms.firstOrNull { it.id == b.otherAtom(cId) }?.element == "O"
                }?.otherAtom(cId)
                if (singleO != null) attachSubstituent(singleO, "CH3")
            }

            MutationSpec.ConvertAcidToChloride -> {
                val cId = selectedSite.primaryAtomId
                val singleO = bonds.firstOrNull { b ->
                    b.order == SynthesisBondOrder.SINGLE &&
                        (b.atom1Id == cId || b.atom2Id == cId) &&
                        atoms.firstOrNull { it.id == b.otherAtom(cId) }?.element == "O"
                }?.otherAtom(cId)
                if (singleO != null) {
                    val idx = atoms.indexOfFirst { it.id == singleO }
                    if (idx >= 0) atoms[idx] = atoms[idx].copy(element = "Cl")
                }
            }

            MutationSpec.ConvertAcidToAmide -> {
                val cId = selectedSite.primaryAtomId
                val leaving = bonds.firstOrNull { b ->
                    b.order == SynthesisBondOrder.SINGLE &&
                        (b.atom1Id == cId || b.atom2Id == cId) &&
                        atoms.firstOrNull { it.id == b.otherAtom(cId) }?.element in setOf("O", "Cl", "Br")
                }?.otherAtom(cId)
                if (leaving != null) {
                    val idx = atoms.indexOfFirst { it.id == leaving }
                    if (idx >= 0) atoms[idx] = atoms[idx].copy(element = "N")
                }
            }

            MutationSpec.CrossCoupleAryl -> {
                val halId = selectedSite.primaryAtomId
                val idx = atoms.indexOfFirst { it.id == halId }
                if (idx >= 0) {
                    atoms[idx] = atoms[idx].copy(element = "C")
                }
            }

            MutationSpec.GrignardOnCarbonyl -> {
                val cId = selectedSite.primaryAtomId
                val doubleO = bonds.firstOrNull { b ->
                    b.order == SynthesisBondOrder.DOUBLE &&
                        (b.atom1Id == cId || b.atom2Id == cId) &&
                        atoms.firstOrNull { it.id == b.otherAtom(cId) }?.element == "O"
                }
                if (doubleO != null) {
                    val idx = bonds.indexOfFirst { it.id == doubleO.id }
                    if (idx >= 0) bonds[idx] = bonds[idx].copy(order = SynthesisBondOrder.SINGLE)
                }
                attachSubstituent(cId, "CH3")
            }

            MutationSpec.NoOp -> return molecule
        }

        return MolSketchGraphAdapter.enrichProperties(currentMolecule())
    }

    /**
     * Selects the midpoint angle of the largest open angular sector around [atomId]
     * so newly attached bonds point cleanly away from all existing neighbors.
     */
    internal fun bestOutwardAngle(
        atomId: Int,
        atoms: List<SynthesisAtom>,
        bonds: List<SynthesisBond>
    ): Double {
        val anchor = atoms.firstOrNull { it.id == atomId } ?: return 0.0
        val angles = bonds.mapNotNull { bond ->
            val nbId = bond.otherAtom(atomId) ?: return@mapNotNull null
            val nb = atoms.firstOrNull { it.id == nbId } ?: return@mapNotNull null
            val raw = atan2((nb.y - anchor.y).toDouble(), (nb.x - anchor.x).toDouble())
            if (raw < 0) raw + 2.0 * PI else raw
        }.sorted()

        if (angles.isEmpty()) return -PI / 6.0
        if (angles.size == 1) return angles[0] + PI

        var bestGap = -1.0
        var bestMid = 0.0
        for (i in angles.indices) {
            val a = angles[i]
            val b = if (i == angles.lastIndex) angles[0] + 2.0 * PI else angles[i + 1]
            val gap = b - a
            if (gap > bestGap) {
                bestGap = gap
                bestMid = a + gap / 2.0
            }
        }
        return bestMid
    }
}
