package com.example.ui.calculators.xrd

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

data class CifAtomSite(
    val element: String,
    val x: Double,
    val y: Double,
    val z: Double,
    val occupancy: Double = 1.0
)

data class CifParsedStructure(
    val a: Double,
    val b: Double,
    val c: Double,
    val alphaDeg: Double,
    val betaDeg: Double,
    val gammaDeg: Double,
    val spaceGroup: String,
    val symOps: List<String>,
    val asymmetricSites: List<CifAtomSite>
)

/**
 * Pure-Kotlin lightweight CIF parser and exact general triclinic powder XRD simulator.
 * Computes direct metric tensor G, reciprocal metric tensor G*, full symmetry expansion,
 * complex structure factor F_hkl, Lorentz–Polarization factor LP, and overlap binning.
 */
object CifPowderSimulator {

    private val ELEMENT_Z: Map<String, Int> = mapOf(
        "H" to 1, "He" to 2, "Li" to 3, "Be" to 4, "B" to 5, "C" to 6, "N" to 7, "O" to 8, "F" to 9, "Ne" to 10,
        "Na" to 11, "Mg" to 12, "Al" to 13, "Si" to 14, "P" to 15, "S" to 16, "Cl" to 17, "Ar" to 18,
        "K" to 19, "Ca" to 20, "Sc" to 21, "Ti" to 22, "V" to 23, "Cr" to 24, "Mn" to 25, "Fe" to 26,
        "Co" to 27, "Ni" to 28, "Cu" to 29, "Zn" to 30, "Ga" to 31, "Ge" to 32, "As" to 33, "Se" to 34,
        "Br" to 35, "Kr" to 36, "Rb" to 37, "Sr" to 38, "Y" to 39, "Zr" to 40, "Nb" to 41, "Mo" to 42,
        "Tc" to 43, "Ru" to 44, "Rh" to 45, "Pd" to 46, "Ag" to 47, "Cd" to 48, "In" to 49, "Sn" to 50,
        "Sb" to 51, "Te" to 52, "I" to 53, "Xe" to 54, "Cs" to 55, "Ba" to 56, "La" to 57, "Ce" to 58,
        "Pr" to 59, "Nd" to 60, "Pm" to 61, "Sm" to 62, "Eu" to 63, "Gd" to 64, "Tb" to 65, "Dy" to 66,
        "Ho" to 67, "Er" to 68, "Tm" to 69, "Yb" to 70, "Lu" to 71, "Hf" to 72, "Ta" to 73, "W" to 74,
        "Re" to 75, "Os" to 76, "Ir" to 77, "Pt" to 78, "Au" to 79, "Hg" to 80, "Tl" to 81, "Pb" to 82,
        "Bi" to 83, "Po" to 84, "At" to 85, "Rn" to 86, "Fr" to 87, "Ra" to 88, "Ac" to 89, "Th" to 90,
        "Pa" to 91, "U" to 92
    )

    private val UNCERTAINTY_REGEX = Regex("\\([^)]*\\)")
    private val ELEMENT_EXTRACT_REGEX = Regex("^([A-Z][a-z]?)")

    fun parseCifDouble(raw: String?): Double? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.trim().replace(UNCERTAINTY_REGEX, "").trim()
        if (cleaned == "?" || cleaned == ".") return null
        return cleaned.toDoubleOrNull()?.takeIf { it.isFinite() }
    }

    fun extractElementSymbol(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.trim().trim('\'', '"')
        val match = ELEMENT_EXTRACT_REGEX.find(cleaned)?.groupValues?.get(1) ?: return null
        return when {
            ELEMENT_Z.containsKey(match) -> match
            match.length == 2 && ELEMENT_Z.containsKey(match.take(1)) -> match.take(1)
            else -> null
        }
    }

    fun atomicNumber(symbol: String): Int = ELEMENT_Z[symbol] ?: 6

    private fun tokenizeCifLine(line: String): List<String> {
        val tokens = mutableListOf<String>()
        var i = 0
        val n = line.length
        while (i < n) {
            while (i < n && line[i].isWhitespace()) i++
            if (i >= n) break
            val ch = line[i]
            if (ch == '#') break // inline comment
            if (ch == '\'' || ch == '"') {
                val quote = ch
                i++
                val sb = StringBuilder()
                while (i < n) {
                    if (line[i] == quote && (i + 1 >= n || line[i + 1].isWhitespace())) {
                        i++
                        break
                    }
                    sb.append(line[i])
                    i++
                }
                tokens += sb.toString()
            } else {
                val sb = StringBuilder()
                while (i < n && !line[i].isWhitespace()) {
                    sb.append(line[i])
                    i++
                }
                tokens += sb.toString()
            }
        }
        return tokens
    }

    fun parseCif(cifText: String): CifParsedStructure? {
        var a: Double? = null
        var b: Double? = null
        var c: Double? = null
        var alpha = 90.0
        var beta = 90.0
        var gamma = 90.0
        var spaceGroup = "P1"
        val symOps = mutableListOf<String>()
        val sites = mutableListOf<CifAtomSite>()

        val lines = cifText.lines()
        var idx = 0
        while (idx < lines.size) {
            val rawLine = lines[idx].trim()
            if (rawLine.isEmpty() || rawLine.startsWith("#")) {
                idx++
                continue
            }

            if (rawLine.equals("loop_", ignoreCase = true)) {
                idx++
                val headers = mutableListOf<String>()
                while (idx < lines.size) {
                    val hLine = lines[idx].trim()
                    if (hLine.isEmpty() || hLine.startsWith("#")) {
                        idx++
                        continue
                    }
                    if (hLine.startsWith("_")) {
                        headers += hLine.lowercase()
                        idx++
                    } else break
                }

                // Consume data rows for this loop until next loop_/tag/semicolon block/EOF
                val rowTokens = mutableListOf<String>()
                val hCount = headers.size
                if (hCount == 0) continue

                val isSymLoop = headers.any {
                    it == "_space_group_symop_operation_xyz" || it == "_symmetry_equiv_pos_as_xyz"
                }
                val isAtomLoop = headers.any {
                    it == "_atom_site_fract_x"
                }

                while (idx < lines.size) {
                    val dLine = lines[idx].trim()
                    if (dLine.isEmpty() || dLine.startsWith("#")) {
                        idx++
                        continue
                    }
                    if (dLine.startsWith("_") || dLine.equals("loop_", ignoreCase = true) ||
                        dLine.startsWith("data_") || dLine.startsWith(";")
                    ) {
                        break
                    }
                    if (isSymLoop || isAtomLoop) {
                        rowTokens += tokenizeCifLine(dLine)
                    }
                    idx++
                }

                if (isSymLoop) {
                    val opCol = headers.indexOfFirst {
                        it == "_space_group_symop_operation_xyz" || it == "_symmetry_equiv_pos_as_xyz"
                    }
                    if (opCol >= 0) {
                        var r = 0
                        while (r + hCount <= rowTokens.size) {
                            val op = rowTokens[r + opCol].trim()
                            if (op.isNotEmpty() && op != "?") symOps += op
                            r += hCount
                        }
                    }
                } else if (isAtomLoop) {
                    val typeCol = headers.indexOf("_atom_site_type_symbol")
                    val labelCol = headers.indexOf("_atom_site_label")
                    val xCol = headers.indexOf("_atom_site_fract_x")
                    val yCol = headers.indexOf("_atom_site_fract_y")
                    val zCol = headers.indexOf("_atom_site_fract_z")
                    val occCol = headers.indexOf("_atom_site_occupancy")
                    var r = 0
                    while (r + hCount <= rowTokens.size) {
                        val el = (if (typeCol >= 0) extractElementSymbol(rowTokens[r + typeCol]) else null)
                            ?: (if (labelCol >= 0) extractElementSymbol(rowTokens[r + labelCol]) else null)
                        val fx = if (xCol >= 0) parseCifDouble(rowTokens[r + xCol]) else null
                        val fy = if (yCol >= 0) parseCifDouble(rowTokens[r + yCol]) else null
                        val fz = if (zCol >= 0) parseCifDouble(rowTokens[r + zCol]) else null
                        val occ = if (occCol >= 0) (parseCifDouble(rowTokens[r + occCol]) ?: 1.0) else 1.0
                        if (el != null && fx != null && fy != null && fz != null && occ > 0.0) {
                            sites += CifAtomSite(el, fx, fy, fz, occ.coerceIn(0.0, 1.0))
                        }
                        r += hCount
                    }
                }
                continue
            }

            if (rawLine.startsWith("_")) {
                val toks = tokenizeCifLine(rawLine)
                if (toks.size >= 2) {
                    val key = toks[0].lowercase()
                    val value = toks[1]
                    when (key) {
                        "_cell_length_a" -> a = parseCifDouble(value)
                        "_cell_length_b" -> b = parseCifDouble(value)
                        "_cell_length_c" -> c = parseCifDouble(value)
                        "_cell_angle_alpha" -> parseCifDouble(value)?.let { alpha = it }
                        "_cell_angle_beta" -> parseCifDouble(value)?.let { beta = it }
                        "_cell_angle_gamma" -> parseCifDouble(value)?.let { gamma = it }
                        "_space_group_name_h-m_alt",
                        "_symmetry_space_group_name_h-m" -> if (spaceGroup == "P1" && value != "?") {
                            spaceGroup = value.trim().trim('\'', '"')
                        }
                    }
                }
            }
            idx++
        }

        val safeA = a ?: return null
        val safeB = b ?: return null
        val safeC = c ?: return null
        if (safeA <= 0.5 || safeB <= 0.5 || safeC <= 0.5 || sites.isEmpty()) return null

        val resolvedOps = if (symOps.isEmpty()) listOf("x,y,z") else symOps
        return CifParsedStructure(
            a = safeA,
            b = safeB,
            c = safeC,
            alphaDeg = alpha,
            betaDeg = beta,
            gammaDeg = gamma,
            spaceGroup = spaceGroup,
            symOps = resolvedOps,
            asymmetricSites = sites
        )
    }

    /** Evaluates a single algebraic CIF symmetry coordinate expression like "1/2+x-y" or "-z+0.25". */
    fun evalSymExpr(expr: String, x: Double, y: Double, z: Double): Double {
        val clean = expr.lowercase().replace(" ", "").replace("+", " +").replace("-", " -").trim()
        val parts = clean.split(Regex("\\s+")).filter { it.isNotEmpty() }
        var total = 0.0
        for (term in parts) {
            val sign = if (term.startsWith("-")) -1.0 else 1.0
            val body = term.removePrefix("+").removePrefix("-")
            when {
                body == "x" -> total += sign * x
                body == "y" -> total += sign * y
                body == "z" -> total += sign * z
                body.contains("/") -> {
                    val frac = body.split("/")
                    val num = frac.getOrNull(0)?.toDoubleOrNull() ?: 0.0
                    val den = frac.getOrNull(1)?.toDoubleOrNull()?.takeIf { abs(it) > 1e-12 } ?: 1.0
                    total += sign * (num / den)
                }
                else -> {
                    val num = body.toDoubleOrNull()
                    if (num != null) total += sign * num
                }
            }
        }
        return wrap01(total)
    }

    private fun wrap01(v: Double): Double {
        val r = v - floor(v)
        return if (r >= 1.0 - 1e-6 || r < 1e-6) 0.0 else r
    }

    private fun periodicDist(u: Double, v: Double): Double {
        val d = abs(u - v)
        return minOf(d, 1.0 - d)
    }

    fun expandUnitCell(structure: CifParsedStructure, maxExpandedSites: Int = 500): List<CifAtomSite> {
        val expanded = mutableListOf<CifAtomSite>()
        for (op in structure.symOps) {
            val comps = op.split(",")
            if (comps.size != 3) continue
            for (site in structure.asymmetricSites) {
                val nx = evalSymExpr(comps[0], site.x, site.y, site.z)
                val ny = evalSymExpr(comps[1], site.x, site.y, site.z)
                val nz = evalSymExpr(comps[2], site.x, site.y, site.z)
                val dup = expanded.any { prev ->
                    prev.element == site.element &&
                        periodicDist(prev.x, nx) < 1e-3 &&
                        periodicDist(prev.y, ny) < 1e-3 &&
                        periodicDist(prev.z, nz) < 1e-3
                }
                if (!dup) {
                    expanded += CifAtomSite(site.element, nx, ny, nz, site.occupancy)
                    if (expanded.size >= maxExpandedSites) return expanded
                }
            }
        }
        return expanded
    }

    /**
     * Exact general triclinic powder XRD simulator converting a parsed CIF into an XrdReferencePhase
     * storing wavelength-independent d-spacings (Å), normalized relative intensities (0–100), and (hkl).
     */
    fun simulatePowderPhase(
        structure: CifParsedStructure,
        id: String,
        name: String,
        formula: String,
        source: String,
        wavelengthA: Double = XrdAnode.CU_KA.wavelengthA,
        twoThetaMin: Double = 5.0,
        twoThetaMax: Double = 90.0,
        maxPeaks: Int = 40
    ): XrdReferencePhase? {
        val expanded = expandUnitCell(structure)
        if (expanded.isEmpty()) return null

        val alpha = structure.alphaDeg * PI / 180.0
        val beta = structure.betaDeg * PI / 180.0
        val gamma = structure.gammaDeg * PI / 180.0
        val a = structure.a
        val b = structure.b
        val c = structure.c

        // Direct 3x3 metric tensor G
        val g11 = a * a
        val g22 = b * b
        val g33 = c * c
        val g12 = a * b * cos(gamma)
        val g13 = a * c * cos(beta)
        val g23 = b * c * cos(alpha)

        val det = g11 * (g22 * g33 - g23 * g23) -
            g12 * (g12 * g33 - g23 * g13) +
            g13 * (g12 * g23 - g22 * g13)
        if (!det.isFinite() || det <= 1e-9) return null

        // Analytical inverse reciprocal metric tensor G* = G^-1
        val s11 = (g22 * g33 - g23 * g23) / det
        val s22 = (g11 * g33 - g13 * g13) / det
        val s33 = (g11 * g22 - g12 * g12) / det
        val s12 = (g13 * g23 - g12 * g33) / det
        val s13 = (g12 * g23 - g13 * g22) / det
        val s23 = (g12 * g13 - g11 * g23) / det

        val safeMax2T = twoThetaMax.coerceIn(20.0, 140.0)
        val safeMin2T = twoThetaMin.coerceIn(2.0, safeMax2T - 5.0)
        val sinThetaMax = sin((safeMax2T * 0.5) * PI / 180.0).coerceAtLeast(0.05)
        val dMin = wavelengthA / (2.0 * sinThetaMax)

        // Cap Miller bounds gently to keep huge unit cells responsive on mobile
        val hMax = ceil(a / dMin).toInt().coerceIn(1, 16)
        val kMax = ceil(b / dMin).toInt().coerceIn(1, 16)
        val lMax = ceil(c / dMin).toInt().coerceIn(1, 16)

        val siteZ = DoubleArray(expanded.size) { atomicNumber(expanded[it].element).toDouble() }
        val siteO = DoubleArray(expanded.size) { expanded[it].occupancy }
        val siteX = DoubleArray(expanded.size) { expanded[it].x }
        val siteY = DoubleArray(expanded.size) { expanded[it].y }
        val siteZCoord = DoubleArray(expanded.size) { expanded[it].z }

        data class RawReflection(val twoTheta: Double, val d: Double, val intensity: Double, val hkl: String)
        val rawRefs = mutableListOf<RawReflection>()

        val twoPi = 2.0 * PI
        for (h in 0..hMax) {
            val kStart = if (h == 0) 0 else -kMax
            for (k in kStart..kMax) {
                val lStart = if (h == 0 && k == 0) 1 else -lMax
                for (l in lStart..lMax) {
                    val invDSq = h * h * s11 + k * k * s22 + l * l * s33 +
                        2.0 * h * k * s12 + 2.0 * h * l * s13 + 2.0 * k * l * s23
                    if (invDSq <= 1e-12) continue
                    val d = 1.0 / sqrt(invDSq)
                    if (d < dMin) continue

                    val sinTheta = wavelengthA / (2.0 * d)
                    if (sinTheta <= 0.0 || sinTheta >= 0.999) continue
                    val thetaRad = kotlin.math.asin(sinTheta)
                    val twoThetaDeg = 2.0 * thetaRad * 180.0 / PI
                    if (twoThetaDeg < safeMin2T || twoThetaDeg > safeMax2T) continue

                    // Structure factor F_hkl with Friedel multiplicity (2x for half-space)
                    val s = 0.5 / d // sin(theta) / lambda
                    val s2 = s * s
                    var re = 0.0
                    var im = 0.0
                    for (j in expanded.indices) {
                        // Smooth analytic scattering falloff reproducing neutral-atom form factor decay
                        val zj = siteZ[j]
                        val fj = zj * exp(-1.15 * s2) / (1.0 + 1.85 * s2)
                        val w = siteO[j] * fj
                        val phase = twoPi * (h * siteX[j] + k * siteY[j] + l * siteZCoord[j])
                        re += w * cos(phase)
                        im += w * sin(phase)
                    }
                    val fSq = re * re + im * im
                    if (fSq < 1e-6) continue

                    val cosTheta = cos(thetaRad)
                    val cos2Theta = cos(2.0 * thetaRad)
                    val lp = (1.0 + cos2Theta * cos2Theta) / (sinTheta * sinTheta * cosTheta).coerceAtLeast(1e-6)
                    val intensity = 2.0 * fSq * lp // factor 2 for Friedel pair (hkl / -h-k-l)
                    rawRefs += RawReflection(twoThetaDeg, d, intensity, "$h$k$l")
                }
            }
        }

        if (rawRefs.isEmpty()) return null

        // Merge overlapping reflections within Δ2θ < 0.05° (naturally sums multiplicity!)
        val sorted = rawRefs.sortedBy { it.twoTheta }
        data class MergedPeak(var twoThetaWeighted: Double, var dWeighted: Double, var intensity: Double, var bestRefI: Double, var bestHkl: String)
        val merged = mutableListOf<MergedPeak>()
        for (ref in sorted) {
            val prev = merged.lastOrNull()
            if (prev != null && abs(ref.twoTheta - prev.twoThetaWeighted / prev.intensity) < 0.05) {
                prev.twoThetaWeighted += ref.twoTheta * ref.intensity
                prev.dWeighted += ref.d * ref.intensity
                prev.intensity += ref.intensity
                if (ref.intensity > prev.bestRefI) {
                    prev.bestRefI = ref.intensity
                    prev.bestHkl = ref.hkl
                }
            } else {
                merged += MergedPeak(
                    twoThetaWeighted = ref.twoTheta * ref.intensity,
                    dWeighted = ref.d * ref.intensity,
                    intensity = ref.intensity,
                    bestRefI = ref.intensity,
                    bestHkl = ref.hkl
                )
            }
        }

        val maxI = merged.maxOfOrNull { it.intensity }?.coerceAtLeast(1e-9) ?: return null
        val peaks = merged
            .map { mp ->
                val rel = (mp.intensity / maxI * 100.0).toFloat()
                val avgD = (mp.dWeighted / mp.intensity).toFloat()
                RefPeak(avgD, rel, mp.bestHkl)
            }
            .filter { it.intensity >= 1.5f }
            .sortedByDescending { it.intensity }
            .take(maxPeaks)
            .sortedByDescending { it.dSpacing }

        if (peaks.isEmpty()) return null

        val elements = expanded.map { it.element }.distinct()
        val crystalSystem = inferCrystalSystem(a, b, c, structure.alphaDeg, structure.betaDeg, structure.gammaDeg)
        return XrdReferencePhase(
            id = id,
            name = name.ifBlank { formula },
            formula = formula,
            elements = elements,
            crystalSystem = crystalSystem,
            spaceGroup = structure.spaceGroup,
            source = source,
            peaks = peaks
        )
    }

    private fun inferCrystalSystem(
        a: Double, b: Double, c: Double,
        alpha: Double, beta: Double, gamma: Double
    ): String {
        val tolL = 0.02
        val tolA = 0.5
        val abEq = abs(a - b) / maxOf(a, b) < tolL
        val bcEq = abs(b - c) / maxOf(b, c) < tolL
        val a90 = abs(alpha - 90.0) < tolA
        val b90 = abs(beta - 90.0) < tolA
        val g90 = abs(gamma - 90.0) < tolA
        val g120 = abs(gamma - 120.0) < tolA
        return when {
            abEq && bcEq && a90 && b90 && g90 -> "Cubic"
            abEq && !bcEq && a90 && b90 && g90 -> "Tetragonal"
            abEq && a90 && b90 && g120 -> "Hexagonal"
            a90 && b90 && g90 -> "Orthorhombic"
            a90 && g90 && !b90 -> "Monoclinic"
            else -> "Triclinic"
        }
    }
}
