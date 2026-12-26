package com.example.ui.calculators.uvvis

import java.util.Locale
import java.util.UUID
import kotlin.math.abs

/**
 * Pinned UV-Vis spectral feature (λmax peak in Absorbance, or absorption dip in %T / %R).
 */
data class UvVisPeak(
    val id: String = UUID.randomUUID().toString(),
    val wavelengthNm: Double,
    val yValue: Double,
    val note: String = ""
) {
    /** Photon energy E = hc / λ in eV. */
    val photonEnergyEv: Double
        get() = if (wavelengthNm.isFinite() && wavelengthNm > 0.0) {
            UvVisTaucEngine.HC_EV_NM / wavelengthNm
        } else {
            0.0
        }

    fun formatWavelength(): String = String.format(Locale.US, "%.1f nm", wavelengthNm)
    fun formatEnergy(): String = String.format(Locale.US, "%.2f eV", photonEnergyEv)
}

/**
 * Categories for the curated UV-Vis chromophore, nanomaterial, semiconductor & solvent library.
 */
enum class UvVisLibraryCategory(val label: String, val shortLabel: String) {
    ALL("All", "All"),
    ORGANIC_CHROMOPHORES("Organic Chromophores", "Chromophores"),
    NANOMATERIALS_LSPR("Nanomaterials & LSPR", "Nano & LSPR"),
    SEMICONDUCTOR_EG("Semiconductor Eg", "Band Gap Eg"),
    SOLVENT_CUTOFFS("Solvent UV Cutoffs", "Solvent Cutoffs")
}

/**
 * Curated UV-Vis reference entry used by both the live peak matcher and the UV-Vis Library tab.
 */
data class UvVisBandEntry(
    val id: String,
    val category: UvVisLibraryCategory,
    val name: String,
    val formulaOrTransition: String,
    val lambdaMinNm: Double,
    val lambdaMaxNm: Double,
    val representativeLambdaNm: Double? = null,
    val bandGapEv: Double? = null,
    val bandGapLabel: String? = null,
    val intensityOrContext: String,
    val notes: String,
    val searchAliases: String = "",
    val canPinToCanvas: Boolean = true
) {
    val pinWavelengthNm: Double?
        get() = if (!canPinToCanvas) null else representativeLambdaNm ?: ((lambdaMinNm + lambdaMaxNm) * 0.5)

    fun distanceTo(wavelengthNm: Double): Double {
        return when {
            wavelengthNm < lambdaMinNm -> lambdaMinNm - wavelengthNm
            wavelengthNm > lambdaMaxNm -> wavelengthNm - lambdaMaxNm
            else -> {
                val center = representativeLambdaNm ?: ((lambdaMinNm + lambdaMaxNm) * 0.5)
                abs(wavelengthNm - center) * 0.15
            }
        }
    }

    fun rangeLabel(): String {
        return when {
            category == UvVisLibraryCategory.SOLVENT_CUTOFFS ->
                String.format(Locale.US, "Cutoff %.0f nm", lambdaMinNm)
            abs(lambdaMaxNm - lambdaMinNm) < 0.5 ->
                String.format(Locale.US, "%.0f nm", lambdaMinNm)
            else ->
                String.format(Locale.US, "%.0f–%.0f nm", lambdaMinNm, lambdaMaxNm)
        }
    }
}

/**
 * Absorbed vs perceived complementary color for visible-range peaks (380–750 nm).
 */
data class VisibleColorInfo(
    val absorbedName: String,
    val absorbedArgb: Long,
    val perceivedName: String,
    val perceivedArgb: Long
)

/**
 * Returns the absorbed spectral color and perceived complementary color for 380–750 nm peaks.
 * Returns null for UV (< 380 nm) and Near-IR (> 750 nm) wavelengths.
 */
fun visibleColorPair(wavelengthNm: Double): VisibleColorInfo? {
    if (!wavelengthNm.isFinite() || wavelengthNm < 380.0 || wavelengthNm > 750.0) return null
    return when {
        wavelengthNm < 420.0 -> VisibleColorInfo(
            absorbedName = "Violet",
            absorbedArgb = 0xFF7B1FA2,
            perceivedName = "Yellow-Green",
            perceivedArgb = 0xFF9E9D24
        )
        wavelengthNm < 450.0 -> VisibleColorInfo(
            absorbedName = "Indigo",
            absorbedArgb = 0xFF3949AB,
            perceivedName = "Yellow",
            perceivedArgb = 0xFFFBC02D
        )
        wavelengthNm < 490.0 -> VisibleColorInfo(
            absorbedName = "Blue",
            absorbedArgb = 0xFF1E88E5,
            perceivedName = "Orange",
            perceivedArgb = 0xFFFB8C00
        )
        wavelengthNm < 510.0 -> VisibleColorInfo(
            absorbedName = "Cyan",
            absorbedArgb = 0xFF00ACC1,
            perceivedName = "Red-Orange",
            perceivedArgb = 0xFFF4511E
        )
        wavelengthNm < 560.0 -> VisibleColorInfo(
            absorbedName = "Green",
            absorbedArgb = 0xFF43A047,
            perceivedName = "Magenta",
            perceivedArgb = 0xFFD81B60
        )
        wavelengthNm < 585.0 -> VisibleColorInfo(
            absorbedName = "Yellow-Green",
            absorbedArgb = 0xFF9E9D24,
            perceivedName = "Violet",
            perceivedArgb = 0xFF8E24AA
        )
        wavelengthNm < 610.0 -> VisibleColorInfo(
            absorbedName = "Yellow",
            absorbedArgb = 0xFFFDD835,
            perceivedName = "Blue-Violet",
            perceivedArgb = 0xFF5E35B1
        )
        wavelengthNm < 635.0 -> VisibleColorInfo(
            absorbedName = "Orange",
            absorbedArgb = 0xFFFB8C00,
            perceivedName = "Blue",
            perceivedArgb = 0xFF1E88E5
        )
        else -> VisibleColorInfo(
            absorbedName = "Red",
            absorbedArgb = 0xFFD32F2F,
            perceivedName = "Cyan-Green",
            perceivedArgb = 0xFF00897B
        )
    }
}

/**
 * Normalizes Unicode chemical subscripts, Greek letters, arrows, and dashes to plain ASCII
 * so search queries like "TiO2", "pi-pi*", "g-C3N4", "Fe2O3", "NO2", "BiVO4" match Unicode entries.
 */
fun normalizeUvVisText(input: String): String {
    if (input.isEmpty()) return ""
    val sb = StringBuilder(input.length + 8)
    for (ch in input) {
        when (ch) {
            '₀' -> sb.append('0')
            '₁' -> sb.append('1')
            '₂' -> sb.append('2')
            '₃' -> sb.append('3')
            '₄' -> sb.append('4')
            '₅' -> sb.append('5')
            '₆' -> sb.append('6')
            '₇' -> sb.append('7')
            '₈' -> sb.append('8')
            '₉' -> sb.append('9')
            '⁰' -> sb.append('0')
            '¹' -> sb.append('1')
            '²' -> sb.append('2')
            '³' -> sb.append('3')
            '⁺' -> sb.append('+')
            '⁻' -> sb.append('-')
            'π', 'Π' -> sb.append("pi")
            'σ', 'Σ' -> sb.append("sigma")
            'λ', 'Λ' -> sb.append("lambda")
            'α', 'Α' -> sb.append("alpha")
            'β', 'Β' -> sb.append("beta")
            'γ', 'Γ' -> sb.append("gamma")
            'ε' -> sb.append("e")
            '→' -> sb.append("-")
            '–', '—', '−' -> sb.append('-')
            '∗', '×' -> sb.append('*')
            '≡' -> sb.append("=")
            '·', '•' -> sb.append(' ')
            ' ' -> sb.append(' ')
            else -> sb.append(ch.lowercaseChar())
        }
    }
    return sb.toString()
        .replace("pi->pi*", "pi-pi*")
        .replace("n->pi*", "n-pi*")
        .replace("->", "-")
        .replace(Regex("\\s+"), " ")
        .trim()
}

/**
 * Pure Kotlin auto-peak finder for digitized UV-Vis curves.
 * - Absorbance: detects prominent local maxima.
 * - Transmittance (%T) / Reflectance (%R): detects prominent local minima (absorption dips).
 */
fun detectPeaksFromCurve(
    sampledPoints: List<UvVisDataPoint>,
    yAxisQuantity: YAxisQuantity,
    maxPeaks: Int = 8,
    minProminenceFraction: Double = 0.055,
    minSeparationNm: Double = 16.0
): List<UvVisPeak> {
    if (sampledPoints.size < 5) return emptyList()

    val sorted = sampledPoints
        .filter { it.wavelengthNm.isFinite() && it.wavelengthNm > 0.0 && it.yValue.isFinite() }
        .sortedBy { it.wavelengthNm }
    val n = sorted.size
    if (n < 5) return emptyList()

    // Light 3-point smoothing reduces hand-trace jitter while preserving peak positions
    val smoothY = DoubleArray(n) { i ->
        when (i) {
            0 -> (sorted[0].yValue * 2.0 + sorted[1].yValue) / 3.0
            n - 1 -> (sorted[n - 1].yValue * 2.0 + sorted[n - 2].yValue) / 3.0
            else -> (sorted[i - 1].yValue + 2.0 * sorted[i].yValue + sorted[i + 1].yValue) / 4.0
        }
    }

    val yMin = smoothY.minOrNull() ?: 0.0
    val yMax = smoothY.maxOrNull() ?: 0.0
    val ySpan = yMax - yMin
    if (ySpan < 1e-6) return emptyList()

    val findMaxima = (yAxisQuantity == YAxisQuantity.ABSORBANCE)
    // Flip sign for %T and %R so both branches search for maxima of `signal`
    val signal = DoubleArray(n) { i -> if (findMaxima) smoothY[i] else -smoothY[i] }
    val sigMin = signal.minOrNull() ?: 0.0
    val minProminence = ySpan * minProminenceFraction

    data class RawCandidate(val index: Int, val prominence: Double)
    val rawCandidates = mutableListOf<RawCandidate>()

    for (i in 1 until n - 1) {
        val v = signal[i]
        // Plateau-safe local maximum check
        if (v >= signal[i - 1] && v >= signal[i + 1] && (v > signal[i - 1] || v > signal[i + 1])) {
            // Prominence = height above the higher of the two lowest valleys before a taller peak
            var leftMin = v
            var l = i - 1
            while (l >= 0 && signal[l] <= v) {
                if (signal[l] < leftMin) leftMin = signal[l]
                l--
            }
            var rightMin = v
            var r = i + 1
            while (r < n && signal[r] <= v) {
                if (signal[r] < rightMin) rightMin = signal[r]
                r++
            }
            val refBase = if (l < 0 && r >= n) {
                sigMin
            } else if (l < 0) {
                rightMin
            } else if (r >= n) {
                leftMin
            } else {
                maxOf(leftMin, rightMin)
            }
            val prominence = v - refBase
            if (prominence >= minProminence) {
                rawCandidates.add(RawCandidate(i, prominence))
            }
        }
    }

    if (rawCandidates.isEmpty()) {
        // Fallback: if the curve has a clear monotonic peak/shoulder at the global extremum away from edges
        val bestIdx = (1 until n - 1).maxByOrNull { signal[it] } ?: return emptyList()
        val p = sorted[bestIdx]
        return listOf(UvVisPeak(wavelengthNm = p.wavelengthNm, yValue = p.yValue))
    }

    // Greedy non-maximum suppression sorted by strongest prominence
    val kept = mutableListOf<RawCandidate>()
    for (cand in rawCandidates.sortedByDescending { it.prominence }) {
        val wl = sorted[cand.index].wavelengthNm
        if (kept.none { abs(sorted[it.index].wavelengthNm - wl) < minSeparationNm }) {
            kept.add(cand)
            if (kept.size >= maxPeaks) break
        }
    }

    return kept
        .sortedBy { sorted[it.index].wavelengthNm }
        .map { cand ->
            val pt = sorted[cand.index]
            UvVisPeak(
                wavelengthNm = pt.wavelengthNm,
                yValue = pt.yValue
            )
        }
}

/**
 * Curated UV-Vis chromophore, nanomaterial/LSPR, semiconductor band gap, and solvent UV cutoff library.
 */
object UvVisLibraryRepository {

    val entries: List<UvVisBandEntry> = listOf(
        // ── Organic Chromophores & Electronic Transitions (~21 entries) ──────────
        UvVisBandEntry(
            id = "org_alkene",
            category = UvVisLibraryCategory.ORGANIC_CHROMOPHORES,
            name = "Isolated Alkene (C=C)",
            formulaOrTransition = "π→π* transition",
            lambdaMinNm = 175.0,
            lambdaMaxNm = 195.0,
            representativeLambdaNm = 185.0,
            intensityOrContext = "Strong (ε ≈ 10⁴ M⁻¹cm⁻¹)",
            notes = "Vacuum-UV / far-UV absorption; shifts bathochromically with alkyl substitution.",
            searchAliases = "ethylene olefin double bond pi-pi* far uv"
        ),
        UvVisBandEntry(
            id = "org_alkyne",
            category = UvVisLibraryCategory.ORGANIC_CHROMOPHORES,
            name = "Alkyne (C≡C)",
            formulaOrTransition = "π→π* transition",
            lambdaMinNm = 170.0,
            lambdaMaxNm = 185.0,
            representativeLambdaNm = 175.0,
            intensityOrContext = "Medium (ε ≈ 2×10³ M⁻¹cm⁻¹)",
            notes = "Higher energy than isolated alkenes unless conjugated with aryl or carbonyl groups.",
            searchAliases = "acetylene triple bond pi-pi*"
        ),
        UvVisBandEntry(
            id = "org_diene",
            category = UvVisLibraryCategory.ORGANIC_CHROMOPHORES,
            name = "Conjugated Diene (1,3-Butadiene)",
            formulaOrTransition = "π→π* transition (K-band)",
            lambdaMinNm = 215.0,
            lambdaMaxNm = 235.0,
            representativeLambdaNm = 217.0,
            intensityOrContext = "Very strong (ε ≈ 2.1×10⁴ M⁻¹cm⁻¹)",
            notes = "Woodward–Fieser rule: each extra conjugated C=C adds ~30 nm.",
            searchAliases = "butadiene diene conjugated woodward fieser pi-pi*"
        ),
        UvVisBandEntry(
            id = "org_polyene",
            category = UvVisLibraryCategory.ORGANIC_CHROMOPHORES,
            name = "Conjugated Polyene (β-Carotene)",
            formulaOrTransition = "π→π* transition",
            lambdaMinNm = 445.0,
            lambdaMaxNm = 485.0,
            representativeLambdaNm = 452.0,
            intensityOrContext = "Intense (ε ≈ 1.4×10⁵ M⁻¹cm⁻¹)",
            notes = "11 conjugated double bonds push absorption into blue visible light, producing orange color.",
            searchAliases = "beta carotene lycopene carotenoid polyene pigment pi-pi*"
        ),
        UvVisBandEntry(
            id = "org_carbonyl_pi",
            category = UvVisLibraryCategory.ORGANIC_CHROMOPHORES,
            name = "Saturated Carbonyl (C=O)",
            formulaOrTransition = "π→π* transition",
            lambdaMinNm = 180.0,
            lambdaMaxNm = 195.0,
            representativeLambdaNm = 188.0,
            intensityOrContext = "Strong (ε ≈ 10³ M⁻¹cm⁻¹)",
            notes = "High-energy carbonyl transition; typically masked by organic solvent cutoffs.",
            searchAliases = "ketone aldehyde acetone C=O pi-pi*"
        ),
        UvVisBandEntry(
            id = "org_carbonyl_npi",
            category = UvVisLibraryCategory.ORGANIC_CHROMOPHORES,
            name = "Aldehyde / Ketone (R-band)",
            formulaOrTransition = "n→π* transition",
            lambdaMinNm = 270.0,
            lambdaMaxNm = 300.0,
            representativeLambdaNm = 280.0,
            intensityOrContext = "Weak (ε ≈ 10–30 M⁻¹cm⁻¹)",
            notes = "Symmetry-forbidden band showing blue shift in polar hydrogen-bonding solvents.",
            searchAliases = "ketone aldehyde carbonyl acetone C=O n-pi* R-band"
        ),
        UvVisBandEntry(
            id = "org_enone_pi",
            category = UvVisLibraryCategory.ORGANIC_CHROMOPHORES,
            name = "α,β-Unsaturated Ketone (Enone)",
            formulaOrTransition = "π→π* transition",
            lambdaMinNm = 215.0,
            lambdaMaxNm = 250.0,
            representativeLambdaNm = 225.0,
            intensityOrContext = "Strong (ε ≈ 10⁴ M⁻¹cm⁻¹)",
            notes = "Conjugation strongly red-shifts both π→π* and n→π* (310–330 nm) bands.",
            searchAliases = "enone conjugated carbonyl alpha beta unsaturated pi-pi*"
        ),
        UvVisBandEntry(
            id = "org_enone_npi",
            category = UvVisLibraryCategory.ORGANIC_CHROMOPHORES,
            name = "α,β-Unsaturated Ketone (n→π*)",
            formulaOrTransition = "n→π* transition",
            lambdaMinNm = 310.0,
            lambdaMaxNm = 340.0,
            representativeLambdaNm = 320.0,
            intensityOrContext = "Weak (ε ≈ 40–100 M⁻¹cm⁻¹)",
            notes = "Distinctive weak shoulder at longer λ than saturated ketones.",
            searchAliases = "enone conjugated ketone n-pi*"
        ),
        UvVisBandEntry(
            id = "org_acid_ester",
            category = UvVisLibraryCategory.ORGANIC_CHROMOPHORES,
            name = "Carboxylic Acid / Ester",
            formulaOrTransition = "n→π* transition",
            lambdaMinNm = 200.0,
            lambdaMaxNm = 215.0,
            representativeLambdaNm = 205.0,
            intensityOrContext = "Weak (ε ≈ 50–100 M⁻¹cm⁻¹)",
            notes = "Lone pair donation from –OR/–OH raises the π* level, blue-shifting vs ketones.",
            searchAliases = "COOH COOR acid ester carbonyl n-pi*"
        ),
        UvVisBandEntry(
            id = "org_amide",
            category = UvVisLibraryCategory.ORGANIC_CHROMOPHORES,
            name = "Amide / Peptide Bond",
            formulaOrTransition = "n→π* / π→π* backbone",
            lambdaMinNm = 190.0,
            lambdaMaxNm = 220.0,
            representativeLambdaNm = 214.0,
            intensityOrContext = "Strong below 210 nm; weak tail at 220 nm",
            notes = "Used for peptide backbone monitoring in circular dichroism & HPLC-UV.",
            searchAliases = "peptide protein amide CONH backbone"
        ),
        UvVisBandEntry(
            id = "org_benzene_b",
            category = UvVisLibraryCategory.ORGANIC_CHROMOPHORES,
            name = "Benzene (B-band)",
            formulaOrTransition = "Aromatic π→π* (¹A₁g→¹B₂u)",
            lambdaMinNm = 248.0,
            lambdaMaxNm = 262.0,
            representativeLambdaNm = 254.0,
            intensityOrContext = "Weak, vibronic (ε ≈ 200 M⁻¹cm⁻¹)",
            notes = "Classic vibronic finger-like fine structure in hexane or vapor phase; E₂ band appears near 203 nm.",
            searchAliases = "aromatic phenyl ring benzene 254 nm pi-pi*"
        ),
        UvVisBandEntry(
            id = "org_toluene",
            category = UvVisLibraryCategory.ORGANIC_CHROMOPHORES,
            name = "Alkylbenzene / Toluene",
            formulaOrTransition = "Aromatic π→π*",
            lambdaMinNm = 258.0,
            lambdaMaxNm = 268.0,
            representativeLambdaNm = 261.0,
            intensityOrContext = "Weak (ε ≈ 220 M⁻¹cm⁻¹)",
            notes = "Slight hyperchromic and bathochromic shift relative to unsubstituted benzene.",
            searchAliases = "toluene xylene alkyl benzene aromatic pi-pi*"
        ),
        UvVisBandEntry(
            id = "org_phenol_aniline",
            category = UvVisLibraryCategory.ORGANIC_CHROMOPHORES,
            name = "Phenol / Aniline",
            formulaOrTransition = "n–π conjugated Ar–OH / Ar–NH₂",
            lambdaMinNm = 268.0,
            lambdaMaxNm = 285.0,
            representativeLambdaNm = 275.0,
            intensityOrContext = "Medium (ε ≈ 1.5–2×10³ M⁻¹cm⁻¹)",
            notes = "Deprotonation of phenol (phenolate, pH > 10) red-shifts band toward 287 nm.",
            searchAliases = "phenol aniline aromatic OH NH2 auxochrome"
        ),
        UvVisBandEntry(
            id = "org_nitro",
            category = UvVisLibraryCategory.ORGANIC_CHROMOPHORES,
            name = "Aromatic Nitro (Ar–NO₂)",
            formulaOrTransition = "CT / π→π* & n→π*",
            lambdaMinNm = 258.0,
            lambdaMaxNm = 285.0,
            representativeLambdaNm = 268.0,
            intensityOrContext = "Strong (ε ≈ 8×10³ M⁻¹cm⁻¹)",
            notes = "Electron-withdrawing –NO₂ yields strong charge-transfer bands (p-nitrophenolate at ~400 nm).",
            searchAliases = "nitrobenzene NO2 p-nitrophenol p-nitrophenolate charge transfer"
        ),
        UvVisBandEntry(
            id = "org_azo",
            category = UvVisLibraryCategory.ORGANIC_CHROMOPHORES,
            name = "Azo Group (–N=N–)",
            formulaOrTransition = "π→π* (315–350 nm) & n→π* (430–470 nm)",
            lambdaMinNm = 420.0,
            lambdaMaxNm = 475.0,
            representativeLambdaNm = 445.0,
            intensityOrContext = "Moderate–strong in visible",
            notes = "Azobenzene trans→cis photoisomerization shifts λmax cleanly under UV/visible light.",
            searchAliases = "azo dye azobenzene N=N n-pi* photoisomer"
        ),
        UvVisBandEntry(
            id = "org_porphyrin_soret",
            category = UvVisLibraryCategory.ORGANIC_CHROMOPHORES,
            name = "Porphyrin (Soret Band)",
            formulaOrTransition = "π→π* (S₀→S₂ transition)",
            lambdaMinNm = 400.0,
            lambdaMaxNm = 430.0,
            representativeLambdaNm = 415.0,
            intensityOrContext = "Extremely intense (ε ≈ 1–5×10⁵ M⁻¹cm⁻¹)",
            notes = "Hallmark sharp band of heme, chlorophyll, and synthetic metalloporphyrins.",
            searchAliases = "heme hemoglobin chlorophyll porphyrin soret b-band"
        ),
        UvVisBandEntry(
            id = "org_porphyrin_q",
            category = UvVisLibraryCategory.ORGANIC_CHROMOPHORES,
            name = "Porphyrin (Q-Bands)",
            formulaOrTransition = "π→π* (S₀→S₁ transitions)",
            lambdaMinNm = 500.0,
            lambdaMaxNm = 650.0,
            representativeLambdaNm = 550.0,
            intensityOrContext = "Weak–medium (4 bands free base; 2 metallated)",
            notes = "Collapse from 4 Q-bands to 2 Q-bands confirms metal ion coordination into the macrocycle.",
            searchAliases = "heme chlorophyll porphyrin q band metalloporphyrin"
        ),
        UvVisBandEntry(
            id = "org_protein_280",
            category = UvVisLibraryCategory.ORGANIC_CHROMOPHORES,
            name = "Protein (Trp / Tyr)",
            formulaOrTransition = "Indole / phenol π→π*",
            lambdaMinNm = 274.0,
            lambdaMaxNm = 285.0,
            representativeLambdaNm = 280.0,
            intensityOrContext = "Standard A₂₈₀ assay",
            notes = "Dominated by tryptophan (ε₂₈₀ ≈ 5500 M⁻¹cm⁻¹) and tyrosine (ε₂₈₀ ≈ 1490 M⁻¹cm⁻¹).",
            searchAliases = "protein tryptophan tyrosine trp tyr a280 peptide bio"
        ),
        UvVisBandEntry(
            id = "org_dna_260",
            category = UvVisLibraryCategory.ORGANIC_CHROMOPHORES,
            name = "Nucleic Acids (DNA / RNA)",
            formulaOrTransition = "Purine / pyrimidine π→π*",
            lambdaMinNm = 256.0,
            lambdaMaxNm = 264.0,
            representativeLambdaNm = 260.0,
            intensityOrContext = "Standard A₂₆₀ assay",
            notes = "Pure dsDNA yields A₂₆₀/A₂₈₀ ≈ 1.8; pure RNA yields ≈ 2.0.",
            searchAliases = "dna rna nucleotide purine pyrimidine a260 bio"
        ),
        UvVisBandEntry(
            id = "org_methylene_blue",
            category = UvVisLibraryCategory.ORGANIC_CHROMOPHORES,
            name = "Methylene Blue (MB)",
            formulaOrTransition = "Thiazine π→π* monomer band",
            lambdaMinNm = 658.0,
            lambdaMaxNm = 670.0,
            representativeLambdaNm = 664.0,
            intensityOrContext = "Very strong (ε ≈ 7.4×10⁴ M⁻¹cm⁻¹)",
            notes = "Standard photocatalysis model dye; dimer shoulder appears near 612 nm at high concentration.",
            searchAliases = "methylene blue MB dye photocatalysis 664 nm"
        ),
        UvVisBandEntry(
            id = "org_rhodamine_b",
            category = UvVisLibraryCategory.ORGANIC_CHROMOPHORES,
            name = "Rhodamine B (RhB)",
            formulaOrTransition = "Xanthene π→π*",
            lambdaMinNm = 548.0,
            lambdaMaxNm = 560.0,
            representativeLambdaNm = 554.0,
            intensityOrContext = "Very strong (ε ≈ 1.06×10⁵ M⁻¹cm⁻¹)",
            notes = "Popular fluorescent dye and photocatalysis probe; N-deethylation shifts λmax toward 498 nm.",
            searchAliases = "rhodamine b RhB dye photocatalysis 554 nm"
        ),
        UvVisBandEntry(
            id = "org_methyl_orange",
            category = UvVisLibraryCategory.ORGANIC_CHROMOPHORES,
            name = "Methyl Orange (MO)",
            formulaOrTransition = "Azo dye π→π* (basic form)",
            lambdaMinNm = 458.0,
            lambdaMaxNm = 472.0,
            representativeLambdaNm = 464.0,
            intensityOrContext = "Strong (pH > 4.4)",
            notes = "Protonates below pH 3.1 to red quinonoid form absorbing near 508 nm.",
            searchAliases = "methyl orange MO azo indicator dye 464 nm"
        ),

        // ── Nanomaterials & LSPR (~6 entries) ────────────────────────────────────
        UvVisBandEntry(
            id = "nano_au_lspr",
            category = UvVisLibraryCategory.NANOMATERIALS_LSPR,
            name = "Gold Nanoparticles (Au NPs)",
            formulaOrTransition = "Localized Surface Plasmon Resonance (LSPR)",
            lambdaMinNm = 518.0,
            lambdaMaxNm = 550.0,
            representativeLambdaNm = 524.0,
            intensityOrContext = "Strong ruby-red colloid",
            notes = "~520 nm for 15–20 nm spheres; red-shifts with larger size, aggregation (>600 nm), or nanorods.",
            searchAliases = "Au gold nanoparticle plasmon lspr colloid nanosphere"
        ),
        UvVisBandEntry(
            id = "nano_ag_lspr",
            category = UvVisLibraryCategory.NANOMATERIALS_LSPR,
            name = "Silver Nanoparticles (Ag NPs)",
            formulaOrTransition = "Localized Surface Plasmon Resonance (LSPR)",
            lambdaMinNm = 395.0,
            lambdaMaxNm = 435.0,
            representativeLambdaNm = 408.0,
            intensityOrContext = "Intense yellow colloid",
            notes = "Very sharp extinction band around 400–415 nm for monodisperse 10–30 nm spherical Ag NPs.",
            searchAliases = "Ag silver nanoparticle plasmon lspr colloid"
        ),
        UvVisBandEntry(
            id = "nano_cu_lspr",
            category = UvVisLibraryCategory.NANOMATERIALS_LSPR,
            name = "Copper Nanoparticles (Cu NPs)",
            formulaOrTransition = "LSPR band",
            lambdaMinNm = 560.0,
            lambdaMaxNm = 585.0,
            representativeLambdaNm = 572.0,
            intensityOrContext = "Moderate–strong reddish-brown",
            notes = "Broader plasmon peak than Au/Ag; surface oxidation weakens and red-shifts the resonance.",
            searchAliases = "Cu copper nanoparticle plasmon lspr"
        ),
        UvVisBandEntry(
            id = "nano_go_230",
            category = UvVisLibraryCategory.NANOMATERIALS_LSPR,
            name = "Graphene Oxide (GO)",
            formulaOrTransition = "C=C π→π* (230 nm) & C=O n→π* (300 nm)",
            lambdaMinNm = 225.0,
            lambdaMaxNm = 236.0,
            representativeLambdaNm = 230.0,
            intensityOrContext = "Sharp main peak + shoulder at ~300 nm",
            notes = "Disappearance of the 300 nm shoulder and red-shift to ~270 nm confirms successful reduction to rGO.",
            searchAliases = "graphene oxide GO carbon nanosheet 230 300 nm"
        ),
        UvVisBandEntry(
            id = "nano_rgo",
            category = UvVisLibraryCategory.NANOMATERIALS_LSPR,
            name = "Reduced Graphene Oxide (rGO)",
            formulaOrTransition = "Restored sp² π→π*",
            lambdaMinNm = 264.0,
            lambdaMaxNm = 278.0,
            representativeLambdaNm = 270.0,
            intensityOrContext = "Broad strong band",
            notes = "Bathochromic shift from 230 nm (GO) to 268–275 nm indicates restored aromatic conjugation.",
            searchAliases = "rGO reduced graphene oxide carbon 270 nm"
        ),
        UvVisBandEntry(
            id = "nano_cqd",
            category = UvVisLibraryCategory.NANOMATERIALS_LSPR,
            name = "Carbon Quantum Dots (CQDs)",
            formulaOrTransition = "sp² core π→π* / surface n→π*",
            lambdaMinNm = 260.0,
            lambdaMaxNm = 360.0,
            representativeLambdaNm = 320.0,
            intensityOrContext = "Strong UV band + visible PL emission",
            notes = "Core π→π* near 260–280 nm; surface N/O functional groups produce a broad tail at 320–360 nm.",
            searchAliases = "CQD carbon dot graphene quantum dot gqd"
        ),

        // ── Semiconductor Band Gap (Eg) Entries (~10 entries) ────────────────────
        UvVisBandEntry(
            id = "semi_zno",
            category = UvVisLibraryCategory.SEMICONDUCTOR_EG,
            name = "Zinc Oxide (ZnO)",
            formulaOrTransition = "Direct band gap",
            lambdaMinNm = 368.0,
            lambdaMaxNm = 387.0,
            representativeLambdaNm = 376.0,
            bandGapEv = 3.30,
            bandGapLabel = "3.20–3.37 eV",
            intensityOrContext = "Sharp UV exciton edge",
            notes = "Wide-band-gap wurtzite semiconductor; exciton peak typically appears around 365–378 nm.",
            searchAliases = "ZnO zinc oxide wurtzite semiconductor photocatalyst 3.2 3.37 eV"
        ),
        UvVisBandEntry(
            id = "semi_tio2_anatase",
            category = UvVisLibraryCategory.SEMICONDUCTOR_EG,
            name = "TiO₂ (Anatase)",
            formulaOrTransition = "Indirect band gap",
            lambdaMinNm = 382.0,
            lambdaMaxNm = 394.0,
            representativeLambdaNm = 387.0,
            bandGapEv = 3.20,
            bandGapLabel = "3.20 eV",
            intensityOrContext = "Sharp UV onset (UV-only)",
            notes = "Benchmark photocatalyst; onset near 387 nm. Use Indirect Allowed (n = ½) in Tauc plot.",
            searchAliases = "TiO2 titania anatase p25 semiconductor 3.2 eV"
        ),
        UvVisBandEntry(
            id = "semi_tio2_rutile",
            category = UvVisLibraryCategory.SEMICONDUCTOR_EG,
            name = "TiO₂ (Rutile)",
            formulaOrTransition = "Indirect/direct onset",
            lambdaMinNm = 408.0,
            lambdaMaxNm = 420.0,
            representativeLambdaNm = 413.0,
            bandGapEv = 3.00,
            bandGapLabel = "3.00 eV",
            intensityOrContext = "UV–Violet onset",
            notes = "Thermodynamically stable polymorph with narrower Eg than anatase (~413 nm edge).",
            searchAliases = "TiO2 titania rutile semiconductor 3.0 eV"
        ),
        UvVisBandEntry(
            id = "semi_cds",
            category = UvVisLibraryCategory.SEMICONDUCTOR_EG,
            name = "Cadmium Sulfide (CdS)",
            formulaOrTransition = "Direct band gap",
            lambdaMinNm = 505.0,
            lambdaMaxNm = 520.0,
            representativeLambdaNm = 512.0,
            bandGapEv = 2.42,
            bandGapLabel = "2.42 eV",
            intensityOrContext = "Bright yellow visible absorber",
            notes = "Direct allowed transition; quantum dots blue-shift below 480 nm with shrinking particle size.",
            searchAliases = "CdS cadmium sulfide semiconductor quantum dot 2.42 eV"
        ),
        UvVisBandEntry(
            id = "semi_cdse",
            category = UvVisLibraryCategory.SEMICONDUCTOR_EG,
            name = "CdSe Quantum Dots",
            formulaOrTransition = "Direct, size-tunable Eg",
            lambdaMinNm = 477.0,
            lambdaMaxNm = 712.0,
            representativeLambdaNm = 580.0,
            bandGapEv = 2.14,
            bandGapLabel = "1.74–2.60 eV",
            intensityOrContext = "Sharp tunable first exciton peak",
            notes = "Size quantization shifts band edge across the entire visible spectrum (~2 nm → ~6 nm diameter).",
            searchAliases = "CdSe quantum dot QD semiconductor 1.74 2.6 eV"
        ),
        UvVisBandEntry(
            id = "semi_g_c3n4",
            category = UvVisLibraryCategory.SEMICONDUCTOR_EG,
            name = "Graphitic Carbon Nitride (g-C₃N₄)",
            formulaOrTransition = "Indirect band gap",
            lambdaMinNm = 445.0,
            lambdaMaxNm = 470.0,
            representativeLambdaNm = 459.0,
            bandGapEv = 2.70,
            bandGapLabel = "2.70 eV",
            intensityOrContext = "Pale yellow visible photocatalyst",
            notes = "Metal-free polymeric semiconductor; strong absorption tail near 455–465 nm.",
            searchAliases = "g-C3N4 C3N4 carbon nitride photocatalyst 2.7 eV"
        ),
        UvVisBandEntry(
            id = "semi_fe2o3",
            category = UvVisLibraryCategory.SEMICONDUCTOR_EG,
            name = "Hematite (α-Fe₂O₃)",
            formulaOrTransition = "Indirect / CT edge",
            lambdaMinNm = 575.0,
            lambdaMaxNm = 610.0,
            representativeLambdaNm = 590.0,
            bandGapEv = 2.10,
            bandGapLabel = "2.0–2.2 eV",
            intensityOrContext = "Red-brown visible absorber",
            notes = "Popular photoanode for water splitting; edge around 590 nm with d–d transitions nearby.",
            searchAliases = "Fe2O3 hematite iron oxide alpha semiconductor 2.1 eV"
        ),
        UvVisBandEntry(
            id = "semi_cuo",
            category = UvVisLibraryCategory.SEMICONDUCTOR_EG,
            name = "Copper(II) Oxide (CuO)",
            formulaOrTransition = "Indirect / direct p-type",
            lambdaMinNm = 827.0,
            lambdaMaxNm = 1033.0,
            representativeLambdaNm = 900.0,
            bandGapEv = 1.35,
            bandGapLabel = "1.2–1.5 eV",
            intensityOrContext = "Dark black NIR absorber",
            notes = "Narrow band gap p-type semiconductor extending deep into the near-infrared.",
            searchAliases = "CuO copper oxide p-type semiconductor 1.2 1.5 eV"
        ),
        UvVisBandEntry(
            id = "semi_bivo4",
            category = UvVisLibraryCategory.SEMICONDUCTOR_EG,
            name = "Bismuth Vanadate (BiVO₄)",
            formulaOrTransition = "Direct band gap (monoclinic)",
            lambdaMinNm = 505.0,
            lambdaMaxNm = 528.0,
            representativeLambdaNm = 517.0,
            bandGapEv = 2.40,
            bandGapLabel = "2.40 eV",
            intensityOrContext = "Vivid yellow visible photocatalyst",
            notes = "Monoclinic scheelite BiVO₄ absorbs up to ~520 nm for solar O₂ evolution.",
            searchAliases = "BiVO4 bismuth vanadate scheelite photoanode 2.4 eV"
        ),
        UvVisBandEntry(
            id = "semi_wo3",
            category = UvVisLibraryCategory.SEMICONDUCTOR_EG,
            name = "Tungsten Trioxide (WO₃)",
            formulaOrTransition = "Indirect band gap",
            lambdaMinNm = 443.0,
            lambdaMaxNm = 477.0,
            representativeLambdaNm = 460.0,
            bandGapEv = 2.70,
            bandGapLabel = "2.60–2.80 eV",
            intensityOrContext = "Yellow-green electrochromic oxide",
            notes = "Used in electrochromic smart windows and Z-scheme photocatalysis.",
            searchAliases = "WO3 tungsten oxide electrochromic 2.6 2.8 eV"
        ),

        // ── Solvent UV Cutoffs (13 entries) ──────────────────────────────────────
        UvVisBandEntry(
            id = "solv_water",
            category = UvVisLibraryCategory.SOLVENT_CUTOFFS,
            name = "Water (H₂O)",
            formulaOrTransition = "HPLC / UV grade cutoff",
            lambdaMinNm = 190.0,
            lambdaMaxNm = 190.0,
            intensityOrContext = "A = 1.0 (1 cm cell)",
            notes = "Best transparency down to 190 nm; ideal for biomolecules and aqueous salts.",
            searchAliases = "water H2O aqueous buffer cutoff 190",
            canPinToCanvas = false
        ),
        UvVisBandEntry(
            id = "solv_acn",
            category = UvVisLibraryCategory.SOLVENT_CUTOFFS,
            name = "Acetonitrile (MeCN)",
            formulaOrTransition = "UV cutoff",
            lambdaMinNm = 190.0,
            lambdaMaxNm = 190.0,
            intensityOrContext = "A = 1.0 (1 cm cell)",
            notes = "Top organic choice for far-UV and HPLC-UV analysis.",
            searchAliases = "acetonitrile ACN MeCN CH3CN cutoff 190",
            canPinToCanvas = false
        ),
        UvVisBandEntry(
            id = "solv_hexane",
            category = UvVisLibraryCategory.SOLVENT_CUTOFFS,
            name = "Hexane",
            formulaOrTransition = "UV cutoff",
            lambdaMinNm = 195.0,
            lambdaMaxNm = 195.0,
            intensityOrContext = "A = 1.0 (1 cm cell)",
            notes = "Non-polar solvent preserving sharp vibronic fine structure in aromatics.",
            searchAliases = "hexane n-hexane alkane cutoff 195",
            canPinToCanvas = false
        ),
        UvVisBandEntry(
            id = "solv_cyclohexane",
            category = UvVisLibraryCategory.SOLVENT_CUTOFFS,
            name = "Cyclohexane",
            formulaOrTransition = "UV cutoff",
            lambdaMinNm = 200.0,
            lambdaMaxNm = 200.0,
            intensityOrContext = "A = 1.0 (1 cm cell)",
            notes = "Excellent non-polar solvent for far-UV chromophores.",
            searchAliases = "cyclohexane cutoff 200",
            canPinToCanvas = false
        ),
        UvVisBandEntry(
            id = "solv_methanol",
            category = UvVisLibraryCategory.SOLVENT_CUTOFFS,
            name = "Methanol (MeOH)",
            formulaOrTransition = "UV cutoff",
            lambdaMinNm = 205.0,
            lambdaMaxNm = 205.0,
            intensityOrContext = "A = 1.0 (1 cm cell)",
            notes = "Common polar protic UV solvent; may blue-shift n→π* bands via H-bonding.",
            searchAliases = "methanol MeOH CH3OH alcohol cutoff 205",
            canPinToCanvas = false
        ),
        UvVisBandEntry(
            id = "solv_ethanol",
            category = UvVisLibraryCategory.SOLVENT_CUTOFFS,
            name = "Ethanol (EtOH)",
            formulaOrTransition = "UV cutoff",
            lambdaMinNm = 205.0,
            lambdaMaxNm = 205.0,
            intensityOrContext = "A = 1.0 (1 cm cell)",
            notes = "Widely used for organic chromophores, dyes, and natural products.",
            searchAliases = "ethanol EtOH alcohol cutoff 205",
            canPinToCanvas = false
        ),
        UvVisBandEntry(
            id = "solv_thf",
            category = UvVisLibraryCategory.SOLVENT_CUTOFFS,
            name = "Tetrahydrofuran (THF)",
            formulaOrTransition = "UV cutoff",
            lambdaMinNm = 212.0,
            lambdaMaxNm = 212.0,
            intensityOrContext = "Unstabilized UV grade",
            notes = "Avoid BHT-stabilized THF below 280 nm because BHT absorbs strongly in the UV.",
            searchAliases = "THF tetrahydrofuran cutoff 212",
            canPinToCanvas = false
        ),
        UvVisBandEntry(
            id = "solv_dcm",
            category = UvVisLibraryCategory.SOLVENT_CUTOFFS,
            name = "Dichloromethane (DCM)",
            formulaOrTransition = "UV cutoff",
            lambdaMinNm = 233.0,
            lambdaMaxNm = 233.0,
            intensityOrContext = "A = 1.0 (1 cm cell)",
            notes = "Volatile; cap quartz cuvette tightly to prevent concentration drift.",
            searchAliases = "DCM dichloromethane methylene chloride CH2Cl2 cutoff 233",
            canPinToCanvas = false
        ),
        UvVisBandEntry(
            id = "solv_chloroform",
            category = UvVisLibraryCategory.SOLVENT_CUTOFFS,
            name = "Chloroform (CHCl₃)",
            formulaOrTransition = "UV cutoff",
            lambdaMinNm = 245.0,
            lambdaMaxNm = 245.0,
            intensityOrContext = "A = 1.0 (1 cm cell)",
            notes = "Masks weak carbonyl π→π* and benzene E₂ bands below 245 nm.",
            searchAliases = "chloroform CHCl3 cutoff 245",
            canPinToCanvas = false
        ),
        UvVisBandEntry(
            id = "solv_dmf",
            category = UvVisLibraryCategory.SOLVENT_CUTOFFS,
            name = "DMF (N,N-Dimethylformamide)",
            formulaOrTransition = "UV cutoff",
            lambdaMinNm = 268.0,
            lambdaMaxNm = 268.0,
            intensityOrContext = "A = 1.0 (1 cm cell)",
            notes = "Amide absorption obscures protein/DNA bands below 270 nm.",
            searchAliases = "DMF dimethylformamide cutoff 268",
            canPinToCanvas = false
        ),
        UvVisBandEntry(
            id = "solv_dmso",
            category = UvVisLibraryCategory.SOLVENT_CUTOFFS,
            name = "DMSO (Dimethyl Sulfoxide)",
            formulaOrTransition = "UV cutoff",
            lambdaMinNm = 268.0,
            lambdaMaxNm = 268.0,
            intensityOrContext = "A = 1.0 (1 cm cell)",
            notes = "Strong UV cutoff below 268 nm; subtract matched blank cuvette carefully.",
            searchAliases = "DMSO dimethyl sulfoxide cutoff 268",
            canPinToCanvas = false
        ),
        UvVisBandEntry(
            id = "solv_toluene",
            category = UvVisLibraryCategory.SOLVENT_CUTOFFS,
            name = "Toluene",
            formulaOrTransition = "UV cutoff",
            lambdaMinNm = 284.0,
            lambdaMaxNm = 284.0,
            intensityOrContext = "A = 1.0 (1 cm cell)",
            notes = "Aromatic ring absorbs strongly below 284 nm; suitable for visible dyes and QDs.",
            searchAliases = "toluene aromatic cutoff 284",
            canPinToCanvas = false
        ),
        UvVisBandEntry(
            id = "solv_acetone",
            category = UvVisLibraryCategory.SOLVENT_CUTOFFS,
            name = "Acetone",
            formulaOrTransition = "UV cutoff",
            lambdaMinNm = 330.0,
            lambdaMaxNm = 330.0,
            intensityOrContext = "A = 1.0 (1 cm cell)",
            notes = "Carbonyl n→π* transition makes acetone opaque below 330 nm.",
            searchAliases = "acetone ketone cutoff 330",
            canPinToCanvas = false
        )
    )

    fun search(query: String, category: UvVisLibraryCategory): List<UvVisBandEntry> {
        val base = if (category == UvVisLibraryCategory.ALL) entries else entries.filter { it.category == category }
        val q = normalizeUvVisText(query)
        if (q.isEmpty()) return base
        val tokens = q.split(' ').filter { it.isNotEmpty() }
        return base.filter { entry ->
            val haystack = normalizeUvVisText(
                buildString {
                    append(entry.name).append(' ')
                    append(entry.formulaOrTransition).append(' ')
                    append(entry.category.label).append(' ')
                    append(entry.intensityOrContext).append(' ')
                    append(entry.notes).append(' ')
                    append(entry.bandGapLabel.orEmpty()).append(' ')
                    append(entry.rangeLabel()).append(' ')
                    append(entry.searchAliases)
                }
            )
            tokens.all { token -> haystack.contains(token) }
        }
    }

    /**
     * Returns top matching chromophore / nanomaterial / semiconductor entries within ±toleranceNm.
     * Solvent cutoffs are excluded from peak matching so users see real spectral assignments first.
     */
    fun findMatches(
        wavelengthNm: Double,
        toleranceNm: Double = 15.0,
        limit: Int = 3
    ): List<UvVisBandEntry> {
        if (!wavelengthNm.isFinite() || wavelengthNm <= 0.0) return emptyList()
        return entries
            .asSequence()
            .filter { it.category != UvVisLibraryCategory.SOLVENT_CUTOFFS }
            .map { entry -> entry to entry.distanceTo(wavelengthNm) }
            .filter { (_, dist) -> dist <= toleranceNm }
            .sortedBy { (_, dist) -> dist }
            .take(limit)
            .map { (entry, _) -> entry }
            .toList()
    }
}
