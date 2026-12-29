package com.example.ui.calculators.synthesisexplorer

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Curated 1-tap starter molecules showcasing site-specific EAS activation/blocking,
 * chemoselectivity (ketone vs ester), α-acidic C–H reactivity, and benzylic/alkene sites.
 */
object SampleMolecules {

    data class SampleEntry(
        val id: String,
        val name: String,
        val highlight: String,
        val molecule: SynthesisMolecule
    )

    private fun benzeneRing(
        startId: Int = 1,
        centerX: Float = 0f,
        centerY: Float = 0f,
        radius: Float = 60f
    ): Pair<List<SynthesisAtom>, List<SynthesisBond>> {
        val atoms = (0 until 6).map { i ->
            val angle = (-90.0 + i * 60.0) * PI / 180.0
            SynthesisAtom(
                id = startId + i,
                element = "C",
                x = centerX + (radius * cos(angle)).toFloat(),
                y = centerY + (radius * sin(angle)).toFloat()
            )
        }
        val bonds = (0 until 6).map { i ->
            val order = if (i % 2 == 0) SynthesisBondOrder.DOUBLE else SynthesisBondOrder.SINGLE
            SynthesisBond(
                id = startId + i,
                atom1Id = startId + i,
                atom2Id = startId + ((i + 1) % 6),
                order = order
            )
        }
        return atoms to bonds
    }

    /** 4-sec-Butylphenol: Phenol (-OH) + ortho-activated aromatic C–H + benzylic C–H. */
    fun fourSecButylphenol(): SynthesisMolecule {
        val (ringAtoms, ringBonds) = benzeneRing(startId = 1)
        val extraAtoms = listOf(
            SynthesisAtom(id = 7, element = "O", x = 0f, y = -120f),
            SynthesisAtom(id = 8, element = "C", x = 0f, y = 120f),
            SynthesisAtom(id = 9, element = "C", x = -52f, y = 150f),
            SynthesisAtom(id = 10, element = "C", x = 52f, y = 150f),
            SynthesisAtom(id = 11, element = "C", x = 52f, y = 210f)
        )
        val extraBonds = listOf(
            SynthesisBond(id = 7, atom1Id = 1, atom2Id = 7, order = SynthesisBondOrder.SINGLE),
            SynthesisBond(id = 8, atom1Id = 4, atom2Id = 8, order = SynthesisBondOrder.SINGLE),
            SynthesisBond(id = 9, atom1Id = 8, atom2Id = 9, order = SynthesisBondOrder.SINGLE),
            SynthesisBond(id = 10, atom1Id = 8, atom2Id = 10, order = SynthesisBondOrder.SINGLE),
            SynthesisBond(id = 11, atom1Id = 10, atom2Id = 11, order = SynthesisBondOrder.SINGLE)
        )
        return MolSketchGraphAdapter.enrichProperties(
            SynthesisMolecule(
                atoms = ringAtoms + extraAtoms,
                bonds = ringBonds + extraBonds,
                title = "4-sec-Butylphenol"
            )
        )
    }

    /** Ethyl 4-Oxopentanoate: Ketone + Ester chemoselectivity showcase. */
    fun ethyl4Oxopentanoate(): SynthesisMolecule {
        val atoms = listOf(
            SynthesisAtom(1, "C", 0f, 0f),         // CH3
            SynthesisAtom(2, "C", 52f, -30f),      // ketone C=O
            SynthesisAtom(3, "O", 52f, -90f),      // ketone =O
            SynthesisAtom(4, "C", 104f, 0f),       // CH2
            SynthesisAtom(5, "C", 156f, -30f),     // CH2
            SynthesisAtom(6, "C", 208f, 0f),       // ester C=O
            SynthesisAtom(7, "O", 208f, 60f),      // ester =O
            SynthesisAtom(8, "O", 260f, -30f),     // ester -O-
            SynthesisAtom(9, "C", 312f, 0f),       // ethyl CH2
            SynthesisAtom(10, "C", 364f, -30f)     // ethyl CH3
        )
        val bonds = listOf(
            SynthesisBond(1, 1, 2, SynthesisBondOrder.SINGLE),
            SynthesisBond(2, 2, 3, SynthesisBondOrder.DOUBLE),
            SynthesisBond(3, 2, 4, SynthesisBondOrder.SINGLE),
            SynthesisBond(4, 4, 5, SynthesisBondOrder.SINGLE),
            SynthesisBond(5, 5, 6, SynthesisBondOrder.SINGLE),
            SynthesisBond(6, 6, 7, SynthesisBondOrder.DOUBLE),
            SynthesisBond(7, 6, 8, SynthesisBondOrder.SINGLE),
            SynthesisBond(8, 8, 9, SynthesisBondOrder.SINGLE),
            SynthesisBond(9, 9, 10, SynthesisBondOrder.SINGLE)
        )
        return MolSketchGraphAdapter.enrichProperties(
            SynthesisMolecule(
                atoms = atoms,
                bonds = bonds,
                title = "Ethyl 4-Oxopentanoate"
            )
        )
    }

    /** Acetophenone: Ketone + α-acidic methyl C–H + deactivated aromatic ring. */
    fun acetophenone(): SynthesisMolecule {
        val (ringAtoms, ringBonds) = benzeneRing(startId = 1)
        val extraAtoms = listOf(
            SynthesisAtom(7, "C", 0f, -120f),      // carbonyl C
            SynthesisAtom(8, "O", -52f, -150f),    // carbonyl =O
            SynthesisAtom(9, "C", 52f, -150f)      // alpha methyl CH3
        )
        val extraBonds = listOf(
            SynthesisBond(7, 1, 7, SynthesisBondOrder.SINGLE),
            SynthesisBond(8, 7, 8, SynthesisBondOrder.DOUBLE),
            SynthesisBond(9, 7, 9, SynthesisBondOrder.SINGLE)
        )
        return MolSketchGraphAdapter.enrichProperties(
            SynthesisMolecule(
                atoms = ringAtoms + extraAtoms,
                bonds = ringBonds + extraBonds,
                title = "Acetophenone"
            )
        )
    }

    /** Nitrobenzene: Strongly deactivated meta-directing ring (Friedel-Crafts blocked). */
    fun nitrobenzene(): SynthesisMolecule {
        val (ringAtoms, ringBonds) = benzeneRing(startId = 1)
        val extraAtoms = listOf(
            SynthesisAtom(7, "N", 0f, -120f, formalCharge = 1),
            SynthesisAtom(8, "O", -52f, -150f),
            SynthesisAtom(9, "O", 52f, -150f, formalCharge = -1)
        )
        val extraBonds = listOf(
            SynthesisBond(7, 1, 7, SynthesisBondOrder.SINGLE),
            SynthesisBond(8, 7, 8, SynthesisBondOrder.DOUBLE),
            SynthesisBond(9, 7, 9, SynthesisBondOrder.SINGLE)
        )
        return MolSketchGraphAdapter.enrichProperties(
            SynthesisMolecule(
                atoms = ringAtoms + extraAtoms,
                bonds = ringBonds + extraBonds,
                title = "Nitrobenzene"
            )
        )
    }

    /** 4-Vinylbenzyl Alcohol: Terminal alkene (C=C) + 1° benzylic alcohol (-CH2OH). */
    fun fourVinylbenzylAlcohol(): SynthesisMolecule {
        val (ringAtoms, ringBonds) = benzeneRing(startId = 1)
        val extraAtoms = listOf(
            SynthesisAtom(7, "C", 0f, -120f),      // vinyl CH
            SynthesisAtom(8, "C", 52f, -150f),     // vinyl =CH2
            SynthesisAtom(9, "C", 0f, 120f),       // benzylic CH2
            SynthesisAtom(10, "O", 52f, 150f)      // -OH
        )
        val extraBonds = listOf(
            SynthesisBond(7, 1, 7, SynthesisBondOrder.SINGLE),
            SynthesisBond(8, 7, 8, SynthesisBondOrder.DOUBLE),
            SynthesisBond(9, 4, 9, SynthesisBondOrder.SINGLE),
            SynthesisBond(10, 9, 10, SynthesisBondOrder.SINGLE)
        )
        return MolSketchGraphAdapter.enrichProperties(
            SynthesisMolecule(
                atoms = ringAtoms + extraAtoms,
                bonds = ringBonds + extraBonds,
                title = "4-Vinylbenzyl Alcohol"
            )
        )
    }

    val all: List<SampleEntry> by lazy {
        listOf(
            SampleEntry(
                id = "4_sec_butylphenol",
                name = "4-sec-Butylphenol",
                highlight = "Phenol • o-Activated • Benzylic C–H",
                molecule = fourSecButylphenol()
            ),
            SampleEntry(
                id = "ethyl_4_oxopentanoate",
                name = "Ethyl 4-Oxopentanoate",
                highlight = "Ketone vs Ester Chemoselectivity",
                molecule = ethyl4Oxopentanoate()
            ),
            SampleEntry(
                id = "acetophenone",
                name = "Acetophenone",
                highlight = "Ketone • α-Acidic C–H • Meta Ring",
                molecule = acetophenone()
            ),
            SampleEntry(
                id = "nitrobenzene",
                name = "Nitrobenzene",
                highlight = "Meta-Directing • FC Blocked",
                molecule = nitrobenzene()
            ),
            SampleEntry(
                id = "4_vinylbenzyl_alcohol",
                name = "4-Vinylbenzyl Alcohol",
                highlight = "Alkene • 1° Benzylic Alcohol",
                molecule = fourVinylbenzylAlcohol()
            )
        )
    }
}

/**
 * Pure-Kotlin Hill-system molecular formula formatter (C, H, then alphabetical)
 * with proper Unicode subscripts for crisp Material 3 UI labels.
 */
object MolecularFormulaFormatter {
    private val SUBSCRIPT = mapOf(
        '0' to '₀', '1' to '₁', '2' to '₂', '3' to '₃', '4' to '₄',
        '5' to '₅', '6' to '₆', '7' to '₇', '8' to '₈', '9' to '₉'
    )

    fun format(rawMolecule: SynthesisMolecule): String {
        if (rawMolecule.atoms.isEmpty()) return ""
        val molecule = if (rawMolecule.atomProperties.isEmpty()) {
            MolSketchGraphAdapter.enrichProperties(rawMolecule)
        } else {
            rawMolecule
        }
        val counts = mutableMapOf<String, Int>()
        var totalH = 0
        for (atom in molecule.atoms) {
            val el = atom.element.trim()
            if (el.isEmpty()) continue
            if (el == "H") {
                totalH += 1
            } else {
                counts[el] = (counts[el] ?: 0) + 1
                totalH += molecule.propertiesOf(atom.id)?.implicitHydrogens ?: 0
            }
        }
        if (totalH > 0) {
            counts["H"] = totalH
        }
        val ordered = buildList {
            if ("C" in counts) add("C" to counts.getValue("C"))
            if ("H" in counts) add("H" to counts.getValue("H"))
            counts.keys
                .filter { it != "C" && it != "H" }
                .sorted()
                .forEach { add(it to counts.getValue(it)) }
        }
        return ordered.joinToString("") { (el, count) ->
            if (count == 1) el else el + count.toString().map { SUBSCRIPT[it] ?: it }.joinToString("")
        }
    }
}
