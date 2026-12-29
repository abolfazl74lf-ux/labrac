package com.example.ui.calculators.synthesisexplorer

import com.example.ui.calculators.reagentselector.formatChemicalText
import java.util.Locale

/**
 * Immutable step record stored inside the multi-step Synthesis Explorer pathway stack.
 */
data class SynthesisPathwayStep(
    val stepNumber: Int,
    val beforeMolecule: SynthesisMolecule,
    val afterMolecule: SynthesisMolecule,
    val beforeFormula: String,
    val afterFormula: String,
    val beforeMolarMass: Double,
    val afterMolarMass: Double,
    val targetSiteLabel: String,
    val reactionTitle: String,
    val reagentFormatted: String,
    val conditionsFormatted: String,
    val selectivityStatus: SelectivityStatus,
    val selectivityNote: String?,
    val linkedReagentId: String? = null,
    val modifiedAtomIds: Set<Int> = emptySet()
)

/**
 * Computes exact molecular weights (g/mol) directly from enriched [SynthesisMolecule]
 * graphs using standard IUPAC atomic weights (including implicit hydrogens).
 */
object SynthesisMolarMassCalculator {

    private val ATOMIC_WEIGHTS: Map<String, Double> = mapOf(
        "H" to 1.008,
        "D" to 2.014,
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
        "Ti" to 47.867,
        "Cr" to 51.996,
        "Mn" to 54.938,
        "Fe" to 55.845,
        "Co" to 58.933,
        "Ni" to 58.693,
        "Cu" to 63.546,
        "Zn" to 65.38,
        "Se" to 78.971,
        "Br" to 79.904,
        "Pd" to 106.42,
        "Ag" to 107.868,
        "Sn" to 118.710,
        "I" to 126.904,
        "Pt" to 195.084,
        "Au" to 196.967,
        "Hg" to 200.592,
        "Pb" to 207.2
    )

    fun computeMolarMass(rawMolecule: SynthesisMolecule): Double {
        if (rawMolecule.atoms.isEmpty()) return 0.0
        val molecule = if (rawMolecule.atomProperties.isEmpty()) {
            MolSketchGraphAdapter.enrichProperties(rawMolecule)
        } else {
            rawMolecule
        }
        var total = 0.0
        var implicitH = 0
        for (atom in molecule.atoms) {
            val el = atom.element.trim()
            if (el.isEmpty()) continue
            total += ATOMIC_WEIGHTS[el] ?: 0.0
            if (el != "H") {
                implicitH += molecule.propertiesOf(atom.id)?.implicitHydrogens ?: 0
            }
        }
        total += implicitH * (ATOMIC_WEIGHTS["H"] ?: 1.008)
        return total
    }

    fun formatMass(mass: Double): String =
        String.format(Locale.US, "%.2f g/mol", mass)
}

/**
 * Pure-Kotlin helper identifying which atom IDs were added or mutated between two graphs.
 */
object SynthesisGraphDiff {
    fun modifiedAtomIds(before: SynthesisMolecule, after: SynthesisMolecule): Set<Int> {
        val beforeMap = before.atoms.associateBy { it.id }
        val changed = mutableSetOf<Int>()
        for (atom in after.atoms) {
            val prev = beforeMap[atom.id]
            if (prev == null || prev.element != atom.element || prev.formalCharge != atom.formalCharge) {
                changed.add(atom.id)
            }
        }
        // Include endpoints of newly added or bond-order-changed bonds so reductions/oxidations glow cleanly
        val beforeBonds = before.bonds.associate { bondKey(it.atom1Id, it.atom2Id) to it.order }
        for (bond in after.bonds) {
            val prevOrder = beforeBonds[bondKey(bond.atom1Id, bond.atom2Id)]
            if (prevOrder == null || prevOrder != bond.order) {
                changed.add(bond.atom1Id)
                changed.add(bond.atom2Id)
            }
        }
        return changed
    }

    private fun bondKey(a: Int, b: Int): Long =
        if (a <= b) (a.toLong() shl 32) or (b.toLong() and 0xFFFFFFFFL)
        else (b.toLong() shl 32) or (a.toLong() and 0xFFFFFFFFL)
}

/**
 * Formats multi-step synthesis pathways cleanly for both Lab Notebook storage
 * and Android Share sheet export using proper Unicode chemical typography.
 */
object SynthesisRouteFormatter {

    fun formatRouteForNotebook(
        startingMolecule: SynthesisMolecule,
        finalMolecule: SynthesisMolecule,
        steps: List<SynthesisPathwayStep>,
        timestampText: String
    ): Pair<String, String> {
        val startName = startingMolecule.title.ifBlank { "Starting Structure" }
        val startFormula = MolecularFormulaFormatter.format(startingMolecule)
        val startMass = SynthesisMolarMassCalculator.formatMass(
            SynthesisMolarMassCalculator.computeMolarMass(startingMolecule)
        )
        val finalFormula = MolecularFormulaFormatter.format(finalMolecule)
        val finalMass = SynthesisMolarMassCalculator.formatMass(
            SynthesisMolarMassCalculator.computeMolarMass(finalMolecule)
        )

        val stepCountLabel = "${steps.size} ${if (steps.size == 1) "Step" else "Steps"}"
        val title = "Synthesis Route — $startName ($stepCountLabel)"
        val body = buildString {
            appendLine("Synthesis Route — $startName")
            appendLine("Logged: $timestampText")
            appendLine("Starting Material: $startName ($startFormula • $startMass)")
            appendLine("Final Product: $finalFormula • $finalMass")
            appendLine("Total Steps: ${steps.size}")
            appendLine()
            appendLine("STEP-BY-STEP SCHEME")
            steps.forEach { step ->
                appendLine("Step ${step.stepNumber}: ${formatChemicalText(step.reactionTitle)}")
                appendLine("  Target Site: ${formatChemicalText(step.targetSiteLabel)}")
                appendLine("  Reagents: ${step.reagentFormatted}")
                if (step.conditionsFormatted.isNotBlank()) {
                    appendLine("  Conditions: ${step.conditionsFormatted}")
                }
                appendLine("  Formula Shift: ${step.beforeFormula} → ${step.afterFormula} (${SynthesisMolarMassCalculator.formatMass(step.afterMolarMass)})")
                val badge = when (step.selectivityStatus) {
                    SelectivityStatus.CHEMOSELECTIVE -> "✓ Chemoselective"
                    SelectivityStatus.CAUTION_COMPETING_GROUP -> "⚠ Competing Group Warning"
                    SelectivityStatus.BLOCKED_UNFAVORABLE -> "✕ Override (Usually Blocked/Unfavorable)"
                }
                appendLine("  Selectivity: $badge")
                if (!step.selectivityNote.isNullOrBlank()) {
                    appendLine("  Note: ${formatChemicalText(step.selectivityNote)}")
                }
                appendLine()
            }
        }.trimEnd()

        return title to body
    }

    fun formatRouteForShare(
        startingMolecule: SynthesisMolecule,
        finalMolecule: SynthesisMolecule,
        steps: List<SynthesisPathwayStep>
    ): String {
        val startName = startingMolecule.title.ifBlank { "Starting Structure" }
        val startFormula = MolecularFormulaFormatter.format(startingMolecule)
        val startMass = SynthesisMolarMassCalculator.formatMass(
            SynthesisMolarMassCalculator.computeMolarMass(startingMolecule)
        )
        val finalFormula = MolecularFormulaFormatter.format(finalMolecule)
        val finalMass = SynthesisMolarMassCalculator.formatMass(
            SynthesisMolarMassCalculator.computeMolarMass(finalMolecule)
        )

        return buildString {
            appendLine("LabRAC Synthesis Explorer — Multi-Step Route")
            appendLine("============================================")
            appendLine("Start: $startName ($startFormula, $startMass)")
            appendLine("End:   $finalFormula ($finalMass)  [${steps.size} ${if (steps.size == 1) "step" else "steps"}]")
            appendLine()
            steps.forEach { step ->
                appendLine("${step.stepNumber}. ${formatChemicalText(step.reactionTitle)}")
                appendLine("   Site: ${formatChemicalText(step.targetSiteLabel)}")
                appendLine("   Reagents: ${step.reagentFormatted}${if (step.conditionsFormatted.isNotBlank()) " | ${step.conditionsFormatted}" else ""}")
                appendLine("   ${step.beforeFormula} → ${step.afterFormula}")
                val selLabel = when (step.selectivityStatus) {
                    SelectivityStatus.CHEMOSELECTIVE -> "✓ Chemoselective"
                    SelectivityStatus.CAUTION_COMPETING_GROUP -> "⚠ Caution"
                    SelectivityStatus.BLOCKED_UNFAVORABLE -> "✕ Unfavorable Override"
                }
                appendLine("   Selectivity: $selLabel${if (!step.selectivityNote.isNullOrBlank()) " — ${formatChemicalText(step.selectivityNote)}" else ""}")
                appendLine()
            }
        }.trimEnd()
    }
}
