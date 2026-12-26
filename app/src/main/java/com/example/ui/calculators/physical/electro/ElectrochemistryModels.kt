package com.example.ui.calculators.physical.electro

import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

const val ELECTRO_R_GAS_J = 8.314462618
const val ELECTRO_FARADAY_C = 96485.33212
const val ELECTRO_KJ_PER_KCAL = 4.184
const val ELECTRO_LN_10 = 2.302585092994046

enum class ElectroTempUnit(val label: String) {
    KELVIN("K"),
    CELSIUS("°C");

    fun toKelvin(value: Double): Double = when (this) {
        KELVIN -> value
        CELSIUS -> value + 273.15
    }

    fun fromKelvin(kelvin: Double): Double = when (this) {
        KELVIN -> kelvin
        CELSIUS -> kelvin - 273.15
    }
}

enum class QInputMode(val label: String) {
    DIRECT_Q("Direct Q"),
    FROM_CONC("From [Prod]/[React]")
}

enum class CellOperationStatus(val badgeLabel: String, val detailLabel: String) {
    GALVANIC("Spontaneous · Galvanic", "Generates electrical work (E > 0)"),
    ELECTROLYTIC("Non-Spontaneous · Electrolytic", "Requires external voltage (E < 0)"),
    EQUILIBRIUM("At Equilibrium", "Dynamic balance (E ≈ 0 V)")
}

data class StoichTerm(
    val species: String,
    val coeff: Int
)

data class HalfCell(
    val name: String,
    val reaction: String,
    val standardPotential: Double, // V vs SHE at 25 °C
    val electrons: Int,
    val oxidizedTerms: List<StoichTerm>,
    val reducedTerms: List<StoichTerm>,
    val anodeDiagram: String,
    val cathodeDiagram: String
)

/**
 * Audited standard reduction potentials (E° vs. SHE at 25 °C, IUPAC/CRC).
 * Sorted from strongest oxidizing agent (most positive E°) to strongest reducing agent.
 */
val STANDARD_HALF_CELLS = listOf(
    HalfCell(
        name = "Fluorine (F₂/F⁻)",
        reaction = "F₂(g) + 2e⁻ → 2F⁻(aq)",
        standardPotential = 2.870,
        electrons = 2,
        oxidizedTerms = listOf(StoichTerm("F₂(g)", 1)),
        reducedTerms = listOf(StoichTerm("F⁻(aq)", 2)),
        anodeDiagram = "Pt(s) | F⁻(aq) | F₂(g)",
        cathodeDiagram = "F₂(g) | F⁻(aq) | Pt(s)"
    ),
    HalfCell(
        name = "Permanganate (MnO₄⁻/Mn²⁺)",
        reaction = "MnO₄⁻ + 8H⁺ + 5e⁻ → Mn²⁺ + 4H₂O",
        standardPotential = 1.510,
        electrons = 5,
        oxidizedTerms = listOf(StoichTerm("MnO₄⁻(aq)", 1), StoichTerm("H⁺(aq)", 8)),
        reducedTerms = listOf(StoichTerm("Mn²⁺(aq)", 1), StoichTerm("H₂O(l)", 4)),
        anodeDiagram = "Pt(s) | Mn²⁺(aq), MnO₄⁻(aq), H⁺(aq)",
        cathodeDiagram = "MnO₄⁻(aq), H⁺(aq), Mn²⁺(aq) | Pt(s)"
    ),
    HalfCell(
        name = "Gold(III) (Au³⁺/Au)",
        reaction = "Au³⁺(aq) + 3e⁻ → Au(s)",
        standardPotential = 1.500,
        electrons = 3,
        oxidizedTerms = listOf(StoichTerm("Au³⁺(aq)", 1)),
        reducedTerms = listOf(StoichTerm("Au(s)", 1)),
        anodeDiagram = "Au(s) | Au³⁺(aq)",
        cathodeDiagram = "Au³⁺(aq) | Au(s)"
    ),
    HalfCell(
        name = "Chlorine (Cl₂/Cl⁻)",
        reaction = "Cl₂(g) + 2e⁻ → 2Cl⁻(aq)",
        standardPotential = 1.360,
        electrons = 2,
        oxidizedTerms = listOf(StoichTerm("Cl₂(g)", 1)),
        reducedTerms = listOf(StoichTerm("Cl⁻(aq)", 2)),
        anodeDiagram = "Pt(s) | Cl⁻(aq) | Cl₂(g)",
        cathodeDiagram = "Cl₂(g) | Cl⁻(aq) | Pt(s)"
    ),
    HalfCell(
        name = "Oxygen / Acid (O₂/H₂O)",
        reaction = "O₂(g) + 4H⁺ + 4e⁻ → 2H₂O(l)",
        standardPotential = 1.229,
        electrons = 4,
        oxidizedTerms = listOf(StoichTerm("O₂(g)", 1), StoichTerm("H⁺(aq)", 4)),
        reducedTerms = listOf(StoichTerm("H₂O(l)", 2)),
        anodeDiagram = "Pt(s) | H₂O(l), H⁺(aq) | O₂(g)",
        cathodeDiagram = "O₂(g) | H⁺(aq), H₂O(l) | Pt(s)"
    ),
    HalfCell(
        name = "Platinum(II) (Pt²⁺/Pt)",
        reaction = "Pt²⁺(aq) + 2e⁻ → Pt(s)",
        standardPotential = 1.180,
        electrons = 2,
        oxidizedTerms = listOf(StoichTerm("Pt²⁺(aq)", 1)),
        reducedTerms = listOf(StoichTerm("Pt(s)", 1)),
        anodeDiagram = "Pt(s) | Pt²⁺(aq)",
        cathodeDiagram = "Pt²⁺(aq) | Pt(s)"
    ),
    HalfCell(
        name = "Bromine (Br₂/Br⁻)",
        reaction = "Br₂(l) + 2e⁻ → 2Br⁻(aq)",
        standardPotential = 1.066,
        electrons = 2,
        oxidizedTerms = listOf(StoichTerm("Br₂(l)", 1)),
        reducedTerms = listOf(StoichTerm("Br⁻(aq)", 2)),
        anodeDiagram = "Pt(s) | Br⁻(aq) | Br₂(l)",
        cathodeDiagram = "Br₂(l) | Br⁻(aq) | Pt(s)"
    ),
    HalfCell(
        name = "Silver (Ag⁺/Ag)",
        reaction = "Ag⁺(aq) + e⁻ → Ag(s)",
        standardPotential = 0.800,
        electrons = 1,
        oxidizedTerms = listOf(StoichTerm("Ag⁺(aq)", 1)),
        reducedTerms = listOf(StoichTerm("Ag(s)", 1)),
        anodeDiagram = "Ag(s) | Ag⁺(aq)",
        cathodeDiagram = "Ag⁺(aq) | Ag(s)"
    ),
    HalfCell(
        name = "Iron(III)/Iron(II) (Fe³⁺/Fe²⁺)",
        reaction = "Fe³⁺(aq) + e⁻ → Fe²⁺(aq)",
        standardPotential = 0.771,
        electrons = 1,
        oxidizedTerms = listOf(StoichTerm("Fe³⁺(aq)", 1)),
        reducedTerms = listOf(StoichTerm("Fe²⁺(aq)", 1)),
        anodeDiagram = "Pt(s) | Fe²⁺(aq), Fe³⁺(aq)",
        cathodeDiagram = "Fe³⁺(aq), Fe²⁺(aq) | Pt(s)"
    ),
    HalfCell(
        name = "Iodine (I₂/I⁻)",
        reaction = "I₂(s) + 2e⁻ → 2I⁻(aq)",
        standardPotential = 0.536,
        electrons = 2,
        oxidizedTerms = listOf(StoichTerm("I₂(s)", 1)),
        reducedTerms = listOf(StoichTerm("I⁻(aq)", 2)),
        anodeDiagram = "Pt(s) | I⁻(aq) | I₂(s)",
        cathodeDiagram = "I₂(s) | I⁻(aq) | Pt(s)"
    ),
    HalfCell(
        name = "Copper(II) (Cu²⁺/Cu)",
        reaction = "Cu²⁺(aq) + 2e⁻ → Cu(s)",
        standardPotential = 0.342,
        electrons = 2,
        oxidizedTerms = listOf(StoichTerm("Cu²⁺(aq)", 1)),
        reducedTerms = listOf(StoichTerm("Cu(s)", 1)),
        anodeDiagram = "Cu(s) | Cu²⁺(aq)",
        cathodeDiagram = "Cu²⁺(aq) | Cu(s)"
    ),
    HalfCell(
        name = "Silver Chloride (AgCl/Ag)",
        reaction = "AgCl(s) + e⁻ → Ag(s) + Cl⁻(aq)",
        standardPotential = 0.222,
        electrons = 1,
        oxidizedTerms = listOf(StoichTerm("AgCl(s)", 1)),
        reducedTerms = listOf(StoichTerm("Ag(s)", 1), StoichTerm("Cl⁻(aq)", 1)),
        anodeDiagram = "Ag(s) | AgCl(s) | Cl⁻(aq)",
        cathodeDiagram = "Cl⁻(aq) | AgCl(s) | Ag(s)"
    ),
    HalfCell(
        name = "Standard Hydrogen (SHE)",
        reaction = "2H⁺(aq) + 2e⁻ → H₂(g)",
        standardPotential = 0.000,
        electrons = 2,
        oxidizedTerms = listOf(StoichTerm("H⁺(aq)", 2)),
        reducedTerms = listOf(StoichTerm("H₂(g)", 1)),
        anodeDiagram = "Pt(s) | H₂(g) | H⁺(aq)",
        cathodeDiagram = "H⁺(aq) | H₂(g) | Pt(s)"
    ),
    HalfCell(
        name = "Lead(II) (Pb²⁺/Pb)",
        reaction = "Pb²⁺(aq) + 2e⁻ → Pb(s)",
        standardPotential = -0.126,
        electrons = 2,
        oxidizedTerms = listOf(StoichTerm("Pb²⁺(aq)", 1)),
        reducedTerms = listOf(StoichTerm("Pb(s)", 1)),
        anodeDiagram = "Pb(s) | Pb²⁺(aq)",
        cathodeDiagram = "Pb²⁺(aq) | Pb(s)"
    ),
    HalfCell(
        name = "Tin(II) (Sn²⁺/Sn)",
        reaction = "Sn²⁺(aq) + 2e⁻ → Sn(s)",
        standardPotential = -0.138,
        electrons = 2,
        oxidizedTerms = listOf(StoichTerm("Sn²⁺(aq)", 1)),
        reducedTerms = listOf(StoichTerm("Sn(s)", 1)),
        anodeDiagram = "Sn(s) | Sn²⁺(aq)",
        cathodeDiagram = "Sn²⁺(aq) | Sn(s)"
    ),
    HalfCell(
        name = "Nickel(II) (Ni²⁺/Ni)",
        reaction = "Ni²⁺(aq) + 2e⁻ → Ni(s)",
        standardPotential = -0.257,
        electrons = 2,
        oxidizedTerms = listOf(StoichTerm("Ni²⁺(aq)", 1)),
        reducedTerms = listOf(StoichTerm("Ni(s)", 1)),
        anodeDiagram = "Ni(s) | Ni²⁺(aq)",
        cathodeDiagram = "Ni²⁺(aq) | Ni(s)"
    ),
    HalfCell(
        name = "Iron(II) (Fe²⁺/Fe)",
        reaction = "Fe²⁺(aq) + 2e⁻ → Fe(s)",
        standardPotential = -0.440,
        electrons = 2,
        oxidizedTerms = listOf(StoichTerm("Fe²⁺(aq)", 1)),
        reducedTerms = listOf(StoichTerm("Fe(s)", 1)),
        anodeDiagram = "Fe(s) | Fe²⁺(aq)",
        cathodeDiagram = "Fe²⁺(aq) | Fe(s)"
    ),
    HalfCell(
        name = "Chromium(III) (Cr³⁺/Cr)",
        reaction = "Cr³⁺(aq) + 3e⁻ → Cr(s)",
        standardPotential = -0.744,
        electrons = 3,
        oxidizedTerms = listOf(StoichTerm("Cr³⁺(aq)", 1)),
        reducedTerms = listOf(StoichTerm("Cr(s)", 1)),
        anodeDiagram = "Cr(s) | Cr³⁺(aq)",
        cathodeDiagram = "Cr³⁺(aq) | Cr(s)"
    ),
    HalfCell(
        name = "Zinc (Zn²⁺/Zn)",
        reaction = "Zn²⁺(aq) + 2e⁻ → Zn(s)",
        standardPotential = -0.762,
        electrons = 2,
        oxidizedTerms = listOf(StoichTerm("Zn²⁺(aq)", 1)),
        reducedTerms = listOf(StoichTerm("Zn(s)", 1)),
        anodeDiagram = "Zn(s) | Zn²⁺(aq)",
        cathodeDiagram = "Zn²⁺(aq) | Zn(s)"
    ),
    HalfCell(
        name = "Aluminum (Al³⁺/Al)",
        reaction = "Al³⁺(aq) + 3e⁻ → Al(s)",
        standardPotential = -1.662,
        electrons = 3,
        oxidizedTerms = listOf(StoichTerm("Al³⁺(aq)", 1)),
        reducedTerms = listOf(StoichTerm("Al(s)", 1)),
        anodeDiagram = "Al(s) | Al³⁺(aq)",
        cathodeDiagram = "Al³⁺(aq) | Al(s)"
    ),
    HalfCell(
        name = "Magnesium (Mg²⁺/Mg)",
        reaction = "Mg²⁺(aq) + 2e⁻ → Mg(s)",
        standardPotential = -2.372,
        electrons = 2,
        oxidizedTerms = listOf(StoichTerm("Mg²⁺(aq)", 1)),
        reducedTerms = listOf(StoichTerm("Mg(s)", 1)),
        anodeDiagram = "Mg(s) | Mg²⁺(aq)",
        cathodeDiagram = "Mg²⁺(aq) | Mg(s)"
    ),
    HalfCell(
        name = "Lithium (Li⁺/Li)",
        reaction = "Li⁺(aq) + e⁻ → Li(s)",
        standardPotential = -3.040,
        electrons = 1,
        oxidizedTerms = listOf(StoichTerm("Li⁺(aq)", 1)),
        reducedTerms = listOf(StoichTerm("Li(s)", 1)),
        anodeDiagram = "Li(s) | Li⁺(aq)",
        cathodeDiagram = "Li⁺(aq) | Li(s)"
    )
)

val DEFAULT_CATHODE_INDEX: Int = STANDARD_HALF_CELLS.indexOfFirst { it.name.startsWith("Copper(II)") }.coerceAtLeast(0)
val DEFAULT_ANODE_INDEX: Int = STANDARD_HALF_CELLS.indexOfFirst { it.name.startsWith("Zinc") }.coerceAtLeast(0)

data class NernstResult(
    val e0Cell: Double,
    val n: Double,
    val q: Double,
    val log10Q: Double,
    val tempK: Double,
    val slopePerDecadeV: Double, // -2.302585 * RT / (nF)
    val eCell: Double,
    val deltaGKj: Double,
    val deltaGKcal: Double,
    val deltaG0Kj: Double,
    val deltaG0Kcal: Double,
    val log10Keq: Double,
    val keqFormatted: String,
    val status: CellOperationStatus,
    val stepByStepMath: String
)

data class BuiltCellResult(
    val cathode: HalfCell,
    val anode: HalfCell,
    val e0Cell: Double,
    val nElectrons: Int,
    val deltaG0Kj: Double,
    val log10Keq: Double,
    val keqFormatted: String,
    val status: CellOperationStatus,
    val iupacDiagram: String,
    val balancedEquation: String
)

object ElectrochemistryEngine {

    fun parseDouble(raw: String): Double? {
        val cleaned = raw.trim().replace(',', '.')
        if (cleaned.isEmpty()) return null
        return cleaned.toDoubleOrNull()?.takeIf { it.isFinite() }
    }

    fun formatFixed(value: Double, decimals: Int = 3): String {
        if (!value.isFinite()) return "—"
        return String.format(Locale.US, "%.${decimals}f", value)
    }

    fun formatKeqFromLog10(log10K: Double): String {
        if (!log10K.isFinite()) return "—"
        return when {
            log10K in -3.0..4.0 -> {
                val k = 10.0.pow(log10K)
                if (abs(k) >= 100.0) String.format(Locale.US, "%.1f", k)
                else if (abs(k) >= 1.0) String.format(Locale.US, "%.3f", k)
                else String.format(Locale.US, "%.4f", k)
            }
            else -> {
                val exp = kotlin.math.floor(log10K)
                val mantissa = 10.0.pow(log10K - exp)
                String.format(Locale.US, "%.2f × 10^%.0f", mantissa, exp)
            }
        }
    }

    fun formatScientific(value: Double): String {
        if (!value.isFinite()) return "—"
        val a = abs(value)
        return when {
            a == 0.0 -> "0"
            a >= 10_000.0 || a < 0.001 -> String.format(Locale.US, "%.3e", value)
            a >= 10.0 -> String.format(Locale.US, "%.2f", value)
            else -> String.format(Locale.US, "%.4f", value)
        }
    }

    fun gcd(a: Int, b: Int): Int {
        var x = abs(a)
        var y = abs(b)
        while (y != 0) {
            val t = y
            y = x % y
            x = t
        }
        return if (x == 0) 1 else x
    }

    fun lcm(a: Int, b: Int): Int {
        if (a <= 0 || b <= 0) return max(1, max(a, b))
        return abs(a / gcd(a, b) * b)
    }

    fun classifyCell(potentialV: Double): CellOperationStatus = when {
        potentialV > 0.001 -> CellOperationStatus.GALVANIC
        potentialV < -0.001 -> CellOperationStatus.ELECTROLYTIC
        else -> CellOperationStatus.EQUILIBRIUM
    }

    fun calculateNernst(
        e0Cell: Double,
        n: Double,
        q: Double,
        tempK: Double
    ): NernstResult? {
        if (!e0Cell.isFinite() || !n.isFinite() || !q.isFinite() || !tempK.isFinite()) return null
        if (n <= 0.0 || q <= 0.0 || tempK <= 0.0) return null

        val rtOverNF = (ELECTRO_R_GAS_J * tempK) / (n * ELECTRO_FARADAY_C)
        val slopeDecade = -ELECTRO_LN_10 * rtOverNF
        val log10Q = log10(q)
        val correctionV = rtOverNF * ln(q)
        val eCell = e0Cell - correctionV

        val dG0Kj = (-n * ELECTRO_FARADAY_C * e0Cell) / 1000.0
        val dGKj = (-n * ELECTRO_FARADAY_C * eCell) / 1000.0
        val dG0Kcal = dG0Kj / ELECTRO_KJ_PER_KCAL
        val dGKcal = dGKj / ELECTRO_KJ_PER_KCAL

        // Keq = 10^(n * E° / (2.302585 * RT / F))
        val denomDecade = (ELECTRO_LN_10 * ELECTRO_R_GAS_J * tempK) / ELECTRO_FARADAY_C
        val log10Keq = (n * e0Cell) / denomDecade
        val status = classifyCell(eCell)
        val keqStr = formatKeqFromLog10(log10Keq)

        val stepMath = buildString {
            appendLine("E_cell = E°_cell − (2.302585·R·T / n·F) · log₁₀(Q)")
            appendLine("T = ${formatFixed(tempK, 2)} K (${formatFixed(tempK - 273.15, 2)} °C)")
            appendLine("Slope = −2.302585·RT/(nF) = ${formatFixed(slopeDecade * 1000.0, 2)} mV/decade")
            appendLine("log₁₀(Q) = log₁₀(${formatScientific(q)}) = ${formatFixed(log10Q, 4)}")
            appendLine("E_cell = ${formatFixed(e0Cell, 3)} − (${formatFixed(correctionV, 4)}) = ${formatFixed(eCell, 4)} V")
            appendLine("ΔG = −n·F·E_cell = ${formatFixed(dGKj, 2)} kJ/mol (${formatFixed(dGKcal, 2)} kcal/mol)")
            appendLine("ΔG° = −n·F·E°_cell = ${formatFixed(dG0Kj, 2)} kJ/mol (${formatFixed(dG0Kcal, 2)} kcal/mol)")
            appendLine("log₁₀(Kₑq) = ${formatFixed(log10Keq, 2)} → Kₑq ≈ $keqStr")
        }.trimEnd()

        return NernstResult(
            e0Cell = e0Cell,
            n = n,
            q = q,
            log10Q = log10Q,
            tempK = tempK,
            slopePerDecadeV = slopeDecade,
            eCell = eCell,
            deltaGKj = dGKj,
            deltaGKcal = dGKcal,
            deltaG0Kj = dG0Kj,
            deltaG0Kcal = dG0Kcal,
            log10Keq = log10Keq,
            keqFormatted = keqStr,
            status = status,
            stepByStepMath = stepMath
        )
    }

    fun synthesizeCell(cathode: HalfCell, anode: HalfCell, tempK: Double = 298.15): BuiltCellResult {
        val e0Cell = cathode.standardPotential - anode.standardPotential
        val nElectrons = lcm(cathode.electrons, anode.electrons)
        val deltaG0Kj = (-nElectrons * ELECTRO_FARADAY_C * e0Cell) / 1000.0
        val denomDecade = (ELECTRO_LN_10 * ELECTRO_R_GAS_J * tempK) / ELECTRO_FARADAY_C
        val log10Keq = (nElectrons * e0Cell) / denomDecade
        val status = classifyCell(e0Cell)
        val iupac = "${anode.anodeDiagram}  ||  ${cathode.cathodeDiagram}"
        val balanced = balanceRedoxEquation(cathode, anode, nElectrons)

        return BuiltCellResult(
            cathode = cathode,
            anode = anode,
            e0Cell = e0Cell,
            nElectrons = nElectrons,
            deltaG0Kj = deltaG0Kj,
            log10Keq = log10Keq,
            keqFormatted = formatKeqFromLog10(log10Keq),
            status = status,
            iupacDiagram = iupac,
            balancedEquation = balanced
        )
    }

    private fun balanceRedoxEquation(cathode: HalfCell, anode: HalfCell, lcmN: Int): String {
        if (cathode == anode) return "No net reaction (identical cathode and anode)"
        val cMult = lcmN / cathode.electrons
        val aMult = lcmN / anode.electrons

        val lhs = linkedMapOf<String, Int>()
        val rhs = linkedMapOf<String, Int>()

        // Reduction (cathode): ox -> red
        cathode.oxidizedTerms.forEach { t -> lhs[t.species] = (lhs[t.species] ?: 0) + t.coeff * cMult }
        cathode.reducedTerms.forEach { t -> rhs[t.species] = (rhs[t.species] ?: 0) + t.coeff * cMult }

        // Oxidation (anode reversed): red -> ox
        anode.reducedTerms.forEach { t -> lhs[t.species] = (lhs[t.species] ?: 0) + t.coeff * aMult }
        anode.oxidizedTerms.forEach { t -> rhs[t.species] = (rhs[t.species] ?: 0) + t.coeff * aMult }

        // Cancel common spectator/intermediate species appearing on both sides (e.g., H⁺, H₂O, Fe²⁺)
        val allSpecies = (lhs.keys + rhs.keys).toSet()
        allSpecies.forEach { sp ->
            val l = lhs[sp] ?: 0
            val r = rhs[sp] ?: 0
            val common = min(l, r)
            if (common > 0) {
                val nl = l - common
                val nr = r - common
                if (nl == 0) lhs.remove(sp) else lhs[sp] = nl
                if (nr == 0) rhs.remove(sp) else rhs[sp] = nr
            }
        }

        val fmtSide: (Map<String, Int>) -> String = { map ->
            map.entries.joinToString(" + ") { (sp, c) -> if (c == 1) sp else "$c $sp" }
        }
        return "${fmtSide(lhs)}  →  ${fmtSide(rhs)}"
    }
}
