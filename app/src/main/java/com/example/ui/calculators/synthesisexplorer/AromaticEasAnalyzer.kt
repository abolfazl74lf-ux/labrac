package com.example.ui.calculators.synthesisexplorer

import kotlin.math.abs
import kotlin.math.min

enum class EasFavoredLevel(val label: String) {
    MAJOR_FAVORED("Major / Favored"),
    MINOR_COMPETING("Minor / Competing"),
    DISFAVORED("Disfavored"),
    SNAR_FAVORED("SₙAr / Chichibabin Site")
}

enum class RingElectronicState(val label: String) {
    STRONGLY_ACTIVATED("Strongly Activated"),
    MODERATELY_ACTIVATED("Moderately Activated"),
    NEUTRAL("Neutral"),
    WEAKLY_DEACTIVATED("Weakly Deactivated"),
    STRONGLY_DEACTIVATED("Strongly Deactivated"),
    ELECTRON_RICH_HETEROCYCLE("Strongly Electron-Rich (π-Excessive)"),
    ELECTRON_DEFICIENT_HETEROCYCLE("Electron-Deficient Heterocycle")
}

data class SubstituentContribution(
    val substituentAtomId: Int,
    val label: String,
    val relationship: String, // "ortho", "meta", "para"
    val tierScore: Int,       // +3, +2, +1, -1, -2, -3
    val isOrthoParaDirector: Boolean
)

data class EasPositionAnalysis(
    val ringId: Int,
    val atomId: Int,
    val ringSystemType: RingSystemType,
    val ringElectronicState: RingElectronicState,
    val favoredLevel: EasFavoredLevel,
    val directingSummary: String,
    val friedelCraftsBlocked: Boolean,
    val friedelCraftsBlockReason: String? = null,
    val isStericallyCrowded: Boolean = false,
    val isSnArSite: Boolean = false,
    val positionLabel: String = "",
    val substituentContributions: List<SubstituentContribution> = emptyList(),
    val reactionNote: String = ""
)

/**
 * Multi-substituent aromatic & heterocyclic EAS / SₙAr regioselectivity analyzer.
 * Uses quantitative Tier +3..-3 directing scores, strongest-activator dominance,
 * steric crowding detection (e.g., C2 of 1,3-disubstituted benzenes), Friedel-Crafts
 * blocking checks, and textbook heterocycle rules (pyridine, pyrrole, furan, thiophene, indole).
 */
object AromaticEasAnalyzer {

    private val HALOGENS = setOf("F", "Cl", "Br", "I")

    fun analyzeAll(
        molecule: PerceivedMolecule,
        ringSystems: List<DetectedRingSystem>
    ): List<EasPositionAnalysis> {
        val adj = buildAdjacency(molecule)
        val results = mutableListOf<EasPositionAnalysis>()
        val seenAtoms = mutableSetOf<Int>()

        for (system in ringSystems) {
            when (system.type) {
                RingSystemType.PYRIDINE_RING ->
                    results += analyzePyridine(molecule, system, adj, seenAtoms)
                RingSystemType.PYRROLE_RING, RingSystemType.FURAN_RING, RingSystemType.THIOPHENE_RING ->
                    results += analyzeFiveMemberedHeterocycle(molecule, system, adj, seenAtoms)
                RingSystemType.INDOLE_RING ->
                    results += analyzeIndole(molecule, system, adj, seenAtoms)
                RingSystemType.BENZENE_RING, RingSystemType.NAPHTHALENE_FUSED, RingSystemType.OTHER_AROMATIC_RING -> {
                    for (ringId in system.ringIds) {
                        val ring = molecule.rings.firstOrNull { it.id == ringId } ?: continue
                        results += analyzeBenzenoidRing(molecule, system, ring, adj, seenAtoms)
                    }
                }
            }
        }
        return results
    }

    private fun analyzeBenzenoidRing(
        molecule: PerceivedMolecule,
        system: DetectedRingSystem,
        ring: PerceivedRing,
        adj: Map<Int, List<Pair<PerceivedAtom, PerceivedBond>>>,
        seenAtoms: MutableSet<Int>
    ): List<EasPositionAnalysis> {
        val ringAtoms = ring.atomIds
        val ringSet = system.atomIds // excludes fused partner carbons from counting as exocyclic substituents on naphthalene!
        val localRingSet = ringAtoms.toSet()

        // Collect all substituents attached directly to this 6-membered ring
        data class AttachedSub(val ringIndex: Int, val ringAtomId: Int, val atom: PerceivedAtom, val label: String, val tier: Int, val isOP: Boolean)
        val substituents = mutableListOf<AttachedSub>()
        var hasUnprotectedAmine = false
        var hasFreePhenol = false

        for (idx in ringAtoms.indices) {
            val rAtomId = ringAtoms[idx]
            val exo = adj[rAtomId].orEmpty()
                .map { it.first }
                .filter { it.element != "H" && it.atomId !in ringSet }
            for (sub in exo) {
                val (label, tier, isOP) = classifySubstituent(sub, rAtomId, adj)
                if (label == "-NH₂" || label == "-NHR" || label == "-NR₂") hasUnprotectedAmine = true
                if (label == "-OH") hasFreePhenol = true
                substituents += AttachedSub(idx, rAtomId, sub, label, tier, isOP)
            }
        }

        // Net ring electronic state
        val netScore = substituents.sumOf { it.tier }
        val maxTier = substituents.maxOfOrNull { it.tier } ?: 0
        val minTier = substituents.minOfOrNull { it.tier } ?: 0
        val isFusedNaphthalene = system.type == RingSystemType.NAPHTHALENE_FUSED

        val ringState = when {
            maxTier >= 3 && minTier > -3 -> RingElectronicState.STRONGLY_ACTIVATED
            netScore >= 3 -> RingElectronicState.STRONGLY_ACTIVATED
            netScore in 1..2 || isFusedNaphthalene -> RingElectronicState.MODERATELY_ACTIVATED
            netScore == 0 -> RingElectronicState.NEUTRAL
            netScore in -2..-1 -> RingElectronicState.WEAKLY_DEACTIVATED
            else -> RingElectronicState.STRONGLY_DEACTIVATED
        }

        // Friedel-Crafts blocking: ANY Tier -2/-3 deactivator OR unprotected amine (-NH2/-NHR/-NR2)
        val deactivatingSubs = substituents.filter { it.tier <= -2 }
        val (fcBlocked, fcReason) = when {
            deactivatingSubs.isNotEmpty() -> {
                val labels = deactivatingSubs.map { it.label }.distinct().joinToString(", ")
                true to "Blocked by deactivating group ($labels) — Friedel-Crafts fails on deactivated rings"
            }
            hasUnprotectedAmine -> {
                true to "Blocked: unprotected aniline complexes strongly with AlCl₃ — protect as acetanilide first"
            }
            hasFreePhenol -> {
                true to "Caution/Blocked: free phenol (-OH) complexes AlCl₃ and causes O-acylation — protect first"
            }
            else -> false to null
        }

        // Determine dominant directing substituent (strongest activator wins!)
        val dominantTier = substituents.maxOfOrNull { it.tier }
        val dominantSubs = if (dominantTier != null) {
            substituents.filter { it.tier == dominantTier }
        } else {
            emptyList()
        }

        val substitutedRingAtomIds = substituents.map { it.ringAtomId }.toSet()
        val out = mutableListOf<EasPositionAnalysis>()

        for (i in ringAtoms.indices) {
            val atomId = ringAtoms[i]
            if (atomId in seenAtoms) continue
            val atom = molecule.atomById(atomId) ?: continue
            if (atom.element != "C" || atom.implicitHydrogens < 1) continue
            seenAtoms.add(atomId)

            val contributions = substituents.mapNotNull { sub ->
                val dist = min(abs(i - sub.ringIndex), ringAtoms.size - abs(i - sub.ringIndex))
                val rel = when (dist) {
                    1 -> "ortho"
                    2 -> "meta"
                    3 -> "para"
                    else -> return@mapNotNull null
                }
                SubstituentContribution(sub.atom.atomId, sub.label, rel, sub.tier, sub.isOP)
            }

            // Steric crowding: C_i sits directly between TWO substituted ortho ring carbons!
            val prevAtomId = ringAtoms[(i + ringAtoms.size - 1) % ringAtoms.size]
            val nextAtomId = ringAtoms[(i + 1) % ringAtoms.size]
            val isStericallyCrowded = prevAtomId in substitutedRingAtomIds && nextAtomId in substitutedRingAtomIds &&
                localRingSet.size == 6

            val favoredLevel = when {
                substituents.isEmpty() -> EasFavoredLevel.MAJOR_FAVORED
                dominantSubs.any { dom ->
                    val dist = min(abs(i - dom.ringIndex), ringAtoms.size - abs(i - dom.ringIndex))
                    val matchesDirector = if (dom.isOP) (dist == 1 || dist == 3) else (dist == 2)
                    matchesDirector
                } -> {
                    if (isStericallyCrowded) EasFavoredLevel.MINOR_COMPETING else EasFavoredLevel.MAJOR_FAVORED
                }
                else -> EasFavoredLevel.DISFAVORED
            }

            val directingSummary = when {
                substituents.isEmpty() && isFusedNaphthalene -> "Activated fused ring C–H (α-position favored)"
                substituents.isEmpty() -> "Unsubstituted equivalent benzene C–H"
                isStericallyCrowded && favoredLevel != EasFavoredLevel.DISFAVORED ->
                    "Sterically Crowded (Low Yield) — flanked by two substituents"
                dominantSubs.isNotEmpty() -> {
                    val domLabels = dominantSubs.map { it.label }.distinct().joinToString(", ")
                    val relText = contributions
                        .filter { c -> dominantSubs.any { it.atom.atomId == c.substituentAtomId } }
                        .map { "${it.relationship} to ${it.label}" }
                        .distinct()
                        .joinToString(", ")
                    when (favoredLevel) {
                        EasFavoredLevel.MAJOR_FAVORED -> "Directed by $domLabels ($relText)"
                        EasFavoredLevel.MINOR_COMPETING -> "Minor / Crowded ($relText)"
                        else -> "Disfavored against $domLabels ($relText)"
                    }
                }
                else -> ringState.label
            }

            val reactionNote = buildString {
                if (isStericallyCrowded) {
                    append("Sterically hindered between two meta substituents — expect low yield; unhindered 4/6-position dominates. ")
                }
                if (fcBlocked && fcReason != null) {
                    append(fcReason)
                } else if (favoredLevel == EasFavoredLevel.MAJOR_FAVORED) {
                    append("Favored site for EAS (Br₂/FeBr₃, HNO₃/H₂SO₄, SO₃/H₂SO₄, Friedel–Crafts).")
                }
            }.trim()

            out += EasPositionAnalysis(
                ringId = ring.id,
                atomId = atomId,
                ringSystemType = system.type,
                ringElectronicState = ringState,
                favoredLevel = favoredLevel,
                directingSummary = directingSummary,
                friedelCraftsBlocked = fcBlocked,
                friedelCraftsBlockReason = fcReason,
                isStericallyCrowded = isStericallyCrowded,
                isSnArSite = false,
                substituentContributions = contributions,
                reactionNote = reactionNote
            )
        }
        return out
    }

    private fun analyzePyridine(
        molecule: PerceivedMolecule,
        system: DetectedRingSystem,
        adj: Map<Int, List<Pair<PerceivedAtom, PerceivedBond>>>,
        seenAtoms: MutableSet<Int>
    ): List<EasPositionAnalysis> {
        val ring = molecule.rings.firstOrNull { it.id in system.ringIds } ?: return emptyList()
        val nIdx = ring.atomIds.indexOfFirst { molecule.atomById(it)?.element == "N" }
        if (nIdx == -1) return emptyList()

        return ring.atomIds.mapIndexedNotNull { idx, atomId ->
            if (atomId in seenAtoms) return@mapIndexedNotNull null
            val atom = molecule.atomById(atomId) ?: return@mapIndexedNotNull null
            if (atom.element != "C" || atom.implicitHydrogens < 1) return@mapIndexedNotNull null
            seenAtoms.add(atomId)

            val dist = min(abs(idx - nIdx), ring.atomIds.size - abs(idx - nIdx))
            val isSnAr = dist == 1 || dist == 3
            val posLabel = when (dist) {
                1 -> "C2/C6 (α to N)"
                2 -> "C3/C5 (β to N)"
                else -> "C4 (γ to N)"
            }
            EasPositionAnalysis(
                ringId = ring.id,
                atomId = atomId,
                ringSystemType = RingSystemType.PYRIDINE_RING,
                ringElectronicState = RingElectronicState.ELECTRON_DEFICIENT_HETEROCYCLE,
                favoredLevel = if (isSnAr) EasFavoredLevel.SNAR_FAVORED else EasFavoredLevel.MINOR_COMPETING,
                directingSummary = if (isSnAr) "$posLabel — SₙAr / Chichibabin site" else "$posLabel — Sluggish EAS site",
                friedelCraftsBlocked = true,
                friedelCraftsBlockReason = "Pyridine ring is strongly electron-deficient and coordinates AlCl₃, blocking Friedel–Crafts",
                isSnArSite = isSnAr,
                positionLabel = posLabel,
                reactionNote = if (isSnAr) {
                    "Electron-deficient at $posLabel: undergoes nucleophilic aromatic substitution (SₙAr) or Chichibabin amination (NaNH₂)."
                } else {
                    "Least deactivated pyridine position; requires forcing EAS conditions."
                }
            )
        }
    }

    private fun analyzeFiveMemberedHeterocycle(
        molecule: PerceivedMolecule,
        system: DetectedRingSystem,
        adj: Map<Int, List<Pair<PerceivedAtom, PerceivedBond>>>,
        seenAtoms: MutableSet<Int>
    ): List<EasPositionAnalysis> {
        val ring = molecule.rings.firstOrNull { it.id in system.ringIds } ?: return emptyList()
        val hetIdx = ring.atomIds.indexOfFirst { molecule.atomById(it)?.element != "C" }
        if (hetIdx == -1) return emptyList()
        val hetEl = molecule.atomById(ring.atomIds[hetIdx])?.element ?: "X"

        return ring.atomIds.mapIndexedNotNull { idx, atomId ->
            if (atomId in seenAtoms) return@mapIndexedNotNull null
            val atom = molecule.atomById(atomId) ?: return@mapIndexedNotNull null
            if (atom.element != "C" || atom.implicitHydrogens < 1) return@mapIndexedNotNull null
            seenAtoms.add(atomId)

            val dist = min(abs(idx - hetIdx), ring.atomIds.size - abs(idx - hetIdx))
            val isAlpha = dist == 1
            val posLabel = if (isAlpha) "C2/C5 (α)" else "C3/C4 (β)"
            EasPositionAnalysis(
                ringId = ring.id,
                atomId = atomId,
                ringSystemType = system.type,
                ringElectronicState = RingElectronicState.ELECTRON_RICH_HETEROCYCLE,
                favoredLevel = if (isAlpha) EasFavoredLevel.MAJOR_FAVORED else EasFavoredLevel.MINOR_COMPETING,
                directingSummary = if (isAlpha) "Major EAS site — $posLabel next to $hetEl" else "Minor EAS site — $posLabel",
                friedelCraftsBlocked = false,
                positionLabel = posLabel,
                reactionNote = if (isAlpha) {
                    "π-Excessive heterocycle: α-position ($posLabel) stabilizes the Wheland intermediate best and reacts rapidly with mild electrophiles."
                } else {
                    "Less favored than α-position; reacts mainly when both C2/C5 positions are blocked."
                }
            )
        }
    }

    private fun analyzeIndole(
        molecule: PerceivedMolecule,
        system: DetectedRingSystem,
        adj: Map<Int, List<Pair<PerceivedAtom, PerceivedBond>>>,
        seenAtoms: MutableSet<Int>
    ): List<EasPositionAnalysis> {
        val fiveRing = system.ringIds.mapNotNull { id -> molecule.rings.firstOrNull { it.id == id } }
            .firstOrNull { it.size == 5 } ?: return emptyList()
        val nAtomId = fiveRing.atomIds.firstOrNull { molecule.atomById(it)?.element == "N" } ?: return emptyList()
        val junctionIds = fiveRing.atomIds.filter { molecule.atomById(it)?.isFusedRingJunction == true }.toSet()

        val out = mutableListOf<EasPositionAnalysis>()
        for (atomId in system.atomIds) {
            if (atomId in seenAtoms) continue
            val atom = molecule.atomById(atomId) ?: continue
            if (atom.element != "C" || atom.implicitHydrogens < 1) continue
            seenAtoms.add(atomId)

            val isInFiveRing = atomId in fiveRing.atomIds
            val adjacentToN = adj[atomId].orEmpty().any { it.first.atomId == nAtomId }
            val isC3 = isInFiveRing && atomId !in junctionIds && !adjacentToN
            val isC2 = isInFiveRing && atomId !in junctionIds && adjacentToN

            val (level, label, note) = when {
                isC3 -> Triple(
                    EasFavoredLevel.MAJOR_FAVORED,
                    "Major EAS site (Indole C3)",
                    "Strongly favored C3 electrophilic substitution preserves full benzene aromaticity in the resonance-stabilized intermediate."
                )
                isC2 -> Triple(
                    EasFavoredLevel.MINOR_COMPETING,
                    "Secondary site (Indole C2)",
                    "Less favored than C3 for EAS; lithiation at C2 is accessible after N-protection."
                )
                else -> Triple(
                    EasFavoredLevel.DISFAVORED,
                    "Benzenoid ring position",
                    "Less reactive toward EAS than the electron-rich pyrrole C3 position."
                )
            }

            out += EasPositionAnalysis(
                ringId = fiveRing.id,
                atomId = atomId,
                ringSystemType = RingSystemType.INDOLE_RING,
                ringElectronicState = RingElectronicState.ELECTRON_RICH_HETEROCYCLE,
                favoredLevel = level,
                directingSummary = label,
                friedelCraftsBlocked = false,
                positionLabel = when {
                    isC3 -> "C3"
                    isC2 -> "C2"
                    else -> "Benzenoid C–H"
                },
                reactionNote = note
            )
        }
        return out
    }

    /**
     * Quantitative substituent directing table (Tier +3..-3, o/p vs meta).
     */
    private fun classifySubstituent(
        sub: PerceivedAtom,
        ringAtomId: Int,
        adj: Map<Int, List<Pair<PerceivedAtom, PerceivedBond>>>
    ): Triple<String, Int, Boolean> {
        val others = adj[sub.atomId].orEmpty().filter { it.first.atomId != ringAtomId && it.first.element != "H" }
        return when (sub.element) {
            "O" -> when {
                sub.formalCharge < 0 -> Triple("-O⁻", +3, true)
                others.isEmpty() -> Triple("-OH", +3, true)
                others.any { (nb, _) ->
                    nb.element == "C" && adj[nb.atomId].orEmpty().any { (n2, b2) ->
                        n2.element == "O" && b2.rawOrder == SynthesisBondOrder.DOUBLE
                    }
                } -> Triple("-OCOR", +2, true)
                else -> Triple("-OR", +2, true)
            }
            "N" -> {
                val hasDoubleO = others.count { (nb, b) -> nb.element == "O" && b.rawOrder == SynthesisBondOrder.DOUBLE }
                val hasAnyO = others.count { (nb, _) -> nb.element == "O" }
                val isAmide = others.any { (nb, _) ->
                    nb.element == "C" && adj[nb.atomId].orEmpty().any { (n2, b2) ->
                        n2.element == "O" && b2.rawOrder == SynthesisBondOrder.DOUBLE
                    }
                }
                when {
                    hasDoubleO >= 2 || (sub.formalCharge >= 1 && hasAnyO >= 2) -> Triple("-NO₂", -3, false)
                    sub.formalCharge >= 1 && others.size >= 3 -> Triple("-NR₃⁺", -3, false)
                    isAmide -> Triple("-NHCOR", +2, true)
                    others.isEmpty() -> Triple("-NH₂", +3, true)
                    others.size == 1 -> Triple("-NHR", +3, true)
                    else -> Triple("-NR₂", +3, true)
                }
            }
            "F", "Cl", "Br", "I" -> Triple("-${sub.element}", -1, true)
            "S" -> {
                val doubleOs = others.count { (nb, b) -> nb.element == "O" && b.rawOrder == SynthesisBondOrder.DOUBLE }
                val singleOs = others.count { (nb, b) -> nb.element == "O" && b.rawOrder == SynthesisBondOrder.SINGLE }
                when {
                    doubleOs >= 2 && singleOs >= 1 -> Triple("-SO₃H", -3, false)
                    doubleOs >= 2 -> Triple("-SO₂R", -2, false)
                    else -> Triple("-SR", +1, true)
                }
            }
            "C" -> {
                val hasTripleN = others.any { (nb, b) -> nb.element == "N" && b.rawOrder == SynthesisBondOrder.TRIPLE }
                val hasDoubleO = others.any { (nb, b) -> nb.element == "O" && b.rawOrder == SynthesisBondOrder.DOUBLE }
                val hasSingleO = others.any { (nb, b) -> nb.element == "O" && b.rawOrder == SynthesisBondOrder.SINGLE }
                val hasSingleN = others.any { (nb, b) -> nb.element == "N" && b.rawOrder == SynthesisBondOrder.SINGLE }
                val hasHal = others.any { (nb, b) -> nb.element in HALOGENS }
                val fCount = others.count { it.first.element == "F" }
                when {
                    hasTripleN -> Triple("-CN", -3, false)
                    fCount >= 3 -> Triple("-CF₃", -3, false)
                    hasDoubleO && hasHal -> Triple("-COCl", -2, false)
                    hasDoubleO && hasSingleN -> Triple("-CONR₂", -2, false)
                    hasDoubleO && hasSingleO -> {
                        val oSub = others.first { it.first.element == "O" && it.second.rawOrder == SynthesisBondOrder.SINGLE }.first
                        val oHasR = adj[oSub.atomId].orEmpty().any { it.first.atomId != sub.atomId && it.first.element != "H" }
                        Triple(if (oHasR) "-COOR" else "-COOH", -2, false)
                    }
                    hasDoubleO -> {
                        val isAld = others.none { it.first.element == "C" }
                        Triple(if (isAld) "-CHO" else "-COR", -2, false)
                    }
                    sub.isAromatic -> Triple("-Ph", +1, true)
                    adj[sub.atomId].orEmpty().any { (_, b) -> b.isLocalizedAlkene } -> Triple("-CH=CH₂", +1, true)
                    else -> Triple("-R", +1, true)
                }
            }
            else -> Triple("-${sub.element}", 0, true)
        }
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
