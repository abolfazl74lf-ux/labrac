package com.example.ui.calculators.eds

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import kotlin.math.abs

class EdsViewModel : ViewModel() {

    private val _searchMode = MutableStateFlow(EdsSearchMode.ENERGY)
    val searchMode: StateFlow<EdsSearchMode> = _searchMode.asStateFlow()

    private val _inputEnergy = MutableStateFlow("")
    val inputEnergy: StateFlow<String> = _inputEnergy.asStateFlow()

    private val _tolerance = MutableStateFlow("0.15")
    val tolerance: StateFlow<String> = _tolerance.asStateFlow()

    private val _elementQuery = MutableStateFlow("")
    val elementQuery: StateFlow<String> = _elementQuery.asStateFlow()

    private val _selectedFamily = MutableStateFlow(EdsLineFamilyFilter.ALL)
    val selectedFamily: StateFlow<EdsLineFamilyFilter> = _selectedFamily.asStateFlow()

    private val _matchResults = MutableStateFlow<List<EdsMatchResult>>(emptyList())
    val matchResults: StateFlow<List<EdsMatchResult>> = _matchResults.asStateFlow()

    private val _filteredLines = MutableStateFlow<List<EdsLine>>(emptyList())
    val filteredLines: StateFlow<List<EdsLine>> = _filteredLines.asStateFlow()

    private val _artifactHints = MutableStateFlow<List<EdsArtifactHint>>(emptyList())
    val artifactHints: StateFlow<List<EdsArtifactHint>> = _artifactHints.asStateFlow()

    private val linesByElement: Map<Int, List<EdsLine>> = edsDatabase
        .groupBy { it.atomicNumber }
        .mapValues { (_, list) -> list.sortedWith(compareBy({ lineOrder(it.lineType) }, { it.energyKeV })) }

    private val majorAlphaLines: List<EdsLine> = edsDatabase
        .filter { it.lineType == "Kα" || it.lineType == "Lα" }
        .sortedBy { it.energyKeV }

    private val majorKAlphaLines: List<EdsLine> = edsDatabase
        .filter { it.lineType == "Kα" }
        .sortedBy { it.energyKeV }

    fun updateSearchMode(mode: EdsSearchMode) {
        _searchMode.value = mode
        recomputeResults()
    }

    fun updateInputEnergy(value: String) {
        val sanitized = value.replace(',', '.').filter { it.isDigit() || it == '.' }
        if (sanitized.count { it == '.' } <= 1) {
            _inputEnergy.value = sanitized
            recomputeResults()
        }
    }

    fun updateTolerance(value: String) {
        val sanitized = value.replace(',', '.').filter { it.isDigit() || it == '.' }
        if (sanitized.count { it == '.' } <= 1) {
            _tolerance.value = sanitized
            recomputeResults()
        }
    }

    fun updateElementQuery(value: String) {
        _elementQuery.value = value
        recomputeResults()
    }

    fun updateFamilyFilter(filter: EdsLineFamilyFilter) {
        _selectedFamily.value = filter
        recomputeResults()
    }

    fun clearActiveQuery() {
        when (_searchMode.value) {
            EdsSearchMode.ENERGY -> _inputEnergy.value = ""
            EdsSearchMode.ELEMENT -> _elementQuery.value = ""
        }
        recomputeResults()
    }

    fun getConfirmationLines(line: EdsLine): List<EdsLine> =
        linesByElement[line.atomicNumber].orEmpty().filterNot {
            it.lineType == line.lineType && abs(it.energyKeV - line.energyKeV) < 0.0001
        }

    fun generateShareText(): String = buildString {
        appendLine("EDS Peak Analyzer Results")
        when (_searchMode.value) {
            EdsSearchMode.ENERGY -> {
                appendLine("Mode: By Energy (keV)")
                appendLine("Target Energy: ${_inputEnergy.value} keV")
                appendLine("Tolerance: ±${_tolerance.value} keV")
            }
            EdsSearchMode.ELEMENT -> {
                appendLine("Mode: By Element")
                appendLine("Query: ${_elementQuery.value.trim()}")
            }
        }
        if (_selectedFamily.value != EdsLineFamilyFilter.ALL) {
            appendLine("Line Filter: ${_selectedFamily.value.label}")
        }
        appendLine()
        appendLine("Matches (${_matchResults.value.size}):")
        _matchResults.value.forEach { item ->
            val l = item.line
            val deltaSuffix = item.deltaKeV?.let { d ->
                String.format(Locale.US, " (Δ %+.3f keV)", d)
            } ?: ""
            appendLine(
                String.format(
                    Locale.US,
                    "• %s (%s, Z=%d) — %s: %.3f keV%s | SEM ≥ %.1f kV",
                    l.name, l.symbol, l.atomicNumber, l.lineType, l.energyKeV, deltaSuffix, l.recommendedMinKv
                )
            )
            if (item.confirmationLines.isNotEmpty()) {
                val confirm = item.confirmationLines.joinToString(", ") {
                    String.format(Locale.US, "%s %.3f keV", it.lineType, it.energyKeV)
                }
                appendLine("  Confirm: $confirm")
            }
        }
        if (_artifactHints.value.isNotEmpty()) {
            appendLine()
            appendLine("Detector Artifact Hints:")
            _artifactHints.value.forEach { appendLine("• ${it.message}") }
        }
    }.trimEnd()

    private fun recomputeResults() {
        val familyCode = _selectedFamily.value.familyCode
        when (_searchMode.value) {
            EdsSearchMode.ENERGY -> {
                val energy = _inputEnergy.value.toDoubleOrNull()
                val tol = _tolerance.value.toDoubleOrNull()?.coerceAtLeast(0.0)
                if (energy != null && tol != null && energy >= 0.0) {
                    val results = edsDatabase
                        .asSequence()
                        .filter { familyCode == null || it.family == familyCode }
                        .filter { abs(it.energyKeV - energy) <= tol }
                        .sortedWith(
                            compareBy(
                                { abs(it.energyKeV - energy) },
                                { it.atomicNumber },
                                { lineOrder(it.lineType) }
                            )
                        )
                        .map { line ->
                            EdsMatchResult(
                                line = line,
                                deltaKeV = line.energyKeV - energy,
                                confirmationLines = getConfirmationLines(line)
                            )
                        }
                        .toList()
                    _matchResults.value = results
                    _filteredLines.value = results.map { it.line }
                    _artifactHints.value = computeArtifactHints(energy)
                } else {
                    _matchResults.value = emptyList()
                    _filteredLines.value = emptyList()
                    _artifactHints.value = emptyList()
                }
            }

            EdsSearchMode.ELEMENT -> {
                val rawQuery = _elementQuery.value.trim()
                _artifactHints.value = emptyList()
                if (rawQuery.isEmpty()) {
                    _matchResults.value = emptyList()
                    _filteredLines.value = emptyList()
                    return
                }
                val zQuery = rawQuery.toIntOrNull()
                val qLower = rawQuery.lowercase(Locale.US)

                val matchedElements = edsDatabase
                    .asSequence()
                    .filter { familyCode == null || it.family == familyCode }
                    .filter { line ->
                        when {
                            zQuery != null -> line.atomicNumber == zQuery
                            else -> line.symbol.lowercase(Locale.US) == qLower ||
                                line.symbol.lowercase(Locale.US).startsWith(qLower) ||
                                line.name.lowercase(Locale.US).contains(qLower)
                        }
                    }
                    .sortedWith(
                        compareBy(
                            { elementMatchRank(it, qLower, zQuery) },
                            { it.atomicNumber },
                            { lineOrder(it.lineType) }
                        )
                    )
                    .map { line ->
                        EdsMatchResult(
                            line = line,
                            deltaKeV = null,
                            confirmationLines = getConfirmationLines(line)
                        )
                    }
                    .toList()

                _matchResults.value = matchedElements
                _filteredLines.value = matchedElements.map { it.line }
            }
        }
    }

    private fun elementMatchRank(line: EdsLine, qLower: String, zQuery: Int?): Int = when {
        zQuery != null && line.atomicNumber == zQuery -> 0
        line.symbol.lowercase(Locale.US) == qLower -> 0
        line.name.lowercase(Locale.US) == qLower -> 1
        line.symbol.lowercase(Locale.US).startsWith(qLower) -> 2
        line.name.lowercase(Locale.US).startsWith(qLower) -> 3
        else -> 4
    }

    private fun computeArtifactHints(energyKeV: Double): List<EdsArtifactHint> {
        if (energyKeV <= 0.5) return emptyList()
        val hints = mutableListOf<EdsArtifactHint>()

        // 1. Silicon Escape Peak: E_escape = E_parent - 1.740 keV => check E_input + 1.740 keV
        val parentEscapeEnergy = energyKeV + SI_K_ALPHA_KEV
        val escapeMatch = majorAlphaLines
            .filter { abs(it.energyKeV - parentEscapeEnergy) <= ESCAPE_PEAK_TOL_KEV }
            .minByOrNull { abs(it.energyKeV - parentEscapeEnergy) }
        if (escapeMatch != null) {
            hints.add(
                EdsArtifactHint(
                    type = EdsArtifactType.SI_ESCAPE_PEAK,
                    sourceLine = escapeMatch,
                    message = String.format(
                        Locale.US,
                        "Possible Si Escape Peak of %s %s (%.3f keV − 1.740 keV)",
                        escapeMatch.name,
                        escapeMatch.lineType,
                        escapeMatch.energyKeV
                    )
                )
            )
        }

        // 2. Sum / Pile-Up Peak (2×): E_sum = 2 × E_parent => check E_input / 2.0
        val halfEnergy = energyKeV / 2.0
        val sumMatch = majorKAlphaLines
            .filter { abs(it.energyKeV - halfEnergy) <= SUM_PEAK_TOL_KEV }
            .minByOrNull { abs(it.energyKeV - halfEnergy) }
        if (sumMatch != null) {
            hints.add(
                EdsArtifactHint(
                    type = EdsArtifactType.SUM_PEAK,
                    sourceLine = sumMatch,
                    message = String.format(
                        Locale.US,
                        "Possible Sum Peak (2×) of %s %s (%.3f keV)",
                        sumMatch.name,
                        sumMatch.lineType,
                        sumMatch.energyKeV
                    )
                )
            )
        }

        return hints
    }

    companion object {
        const val SI_K_ALPHA_KEV = 1.740
        private const val ESCAPE_PEAK_TOL_KEV = 0.08
        private const val SUM_PEAK_TOL_KEV = 0.06

        val TOLERANCE_PRESETS: List<String> = listOf("0.05", "0.10", "0.15", "0.25")
        val QUICK_ELEMENTS: List<String> = listOf("C", "O", "Al", "Si", "P", "S", "Ti", "Fe", "Cu", "Zr", "Mo", "Ag", "Pt", "Au", "Pb")

        private fun lineOrder(lineType: String): Int = when (lineType) {
            "Kα" -> 0
            "Kβ" -> 1
            "Lα" -> 2
            "Lβ" -> 3
            "Mα" -> 4
            "Mβ" -> 5
            else -> 9
        }

        /**
         * Curated NIST / Bearden characteristic X-ray energies (keV) for SEM-EDS microanalysis
         * covering Z = 4 (Be) through Z = 92 (U) with Kα/Kβ, Lα/Lβ, and Mα/Mβ lines.
         */
        val edsDatabase: List<EdsLine> = listOf(
            // Light Elements & Period 2–3 (Kα & Kβ)
            EdsLine(4, "Be", "Beryllium", "Kα", 0.109),
            EdsLine(5, "B", "Boron", "Kα", 0.183),
            EdsLine(6, "C", "Carbon", "Kα", 0.277),
            EdsLine(7, "N", "Nitrogen", "Kα", 0.392),
            EdsLine(8, "O", "Oxygen", "Kα", 0.525),
            EdsLine(9, "F", "Fluorine", "Kα", 0.677),
            EdsLine(10, "Ne", "Neon", "Kα", 0.848),
            EdsLine(11, "Na", "Sodium", "Kα", 1.041),
            EdsLine(11, "Na", "Sodium", "Kβ", 1.071),
            EdsLine(12, "Mg", "Magnesium", "Kα", 1.253),
            EdsLine(12, "Mg", "Magnesium", "Kβ", 1.302),
            EdsLine(13, "Al", "Aluminum", "Kα", 1.486),
            EdsLine(13, "Al", "Aluminum", "Kβ", 1.557),
            EdsLine(14, "Si", "Silicon", "Kα", 1.740),
            EdsLine(14, "Si", "Silicon", "Kβ", 1.836),
            EdsLine(15, "P", "Phosphorus", "Kα", 2.013),
            EdsLine(15, "P", "Phosphorus", "Kβ", 2.139),
            EdsLine(16, "S", "Sulfur", "Kα", 2.307),
            EdsLine(16, "S", "Sulfur", "Kβ", 2.464),
            EdsLine(17, "Cl", "Chlorine", "Kα", 2.622),
            EdsLine(17, "Cl", "Chlorine", "Kβ", 2.816),
            EdsLine(18, "Ar", "Argon", "Kα", 2.957),
            EdsLine(18, "Ar", "Argon", "Kβ", 3.190),

            // Period 4 (Kα & Kβ; plus Lα/Lβ for transition/post-transition metals)
            EdsLine(19, "K", "Potassium", "Kα", 3.313),
            EdsLine(19, "K", "Potassium", "Kβ", 3.590),
            EdsLine(20, "Ca", "Calcium", "Kα", 3.691),
            EdsLine(20, "Ca", "Calcium", "Kβ", 4.013),
            EdsLine(21, "Sc", "Scandium", "Kα", 4.089),
            EdsLine(21, "Sc", "Scandium", "Kβ", 4.460),
            EdsLine(22, "Ti", "Titanium", "Kα", 4.508),
            EdsLine(22, "Ti", "Titanium", "Kβ", 4.932),
            EdsLine(22, "Ti", "Titanium", "Lα", 0.452),
            EdsLine(23, "V", "Vanadium", "Kα", 4.950),
            EdsLine(23, "V", "Vanadium", "Kβ", 5.427),
            EdsLine(23, "V", "Vanadium", "Lα", 0.511),
            EdsLine(24, "Cr", "Chromium", "Kα", 5.412),
            EdsLine(24, "Cr", "Chromium", "Kβ", 5.947),
            EdsLine(24, "Cr", "Chromium", "Lα", 0.573),
            EdsLine(25, "Mn", "Manganese", "Kα", 5.895),
            EdsLine(25, "Mn", "Manganese", "Kβ", 6.490),
            EdsLine(25, "Mn", "Manganese", "Lα", 0.637),
            EdsLine(26, "Fe", "Iron", "Kα", 6.400),
            EdsLine(26, "Fe", "Iron", "Kβ", 7.058),
            EdsLine(26, "Fe", "Iron", "Lα", 0.705),
            EdsLine(27, "Co", "Cobalt", "Kα", 6.925),
            EdsLine(27, "Co", "Cobalt", "Kβ", 7.649),
            EdsLine(27, "Co", "Cobalt", "Lα", 0.776),
            EdsLine(28, "Ni", "Nickel", "Kα", 7.478),
            EdsLine(28, "Ni", "Nickel", "Kβ", 8.265),
            EdsLine(28, "Ni", "Nickel", "Lα", 0.851),
            EdsLine(29, "Cu", "Copper", "Kα", 8.041),
            EdsLine(29, "Cu", "Copper", "Kβ", 8.905),
            EdsLine(29, "Cu", "Copper", "Lα", 0.930),
            EdsLine(29, "Cu", "Copper", "Lβ", 0.950),
            EdsLine(30, "Zn", "Zinc", "Kα", 8.631),
            EdsLine(30, "Zn", "Zinc", "Kβ", 9.572),
            EdsLine(30, "Zn", "Zinc", "Lα", 1.012),
            EdsLine(30, "Zn", "Zinc", "Lβ", 1.035),
            EdsLine(31, "Ga", "Gallium", "Kα", 9.243),
            EdsLine(31, "Ga", "Gallium", "Kβ", 10.264),
            EdsLine(31, "Ga", "Gallium", "Lα", 1.098),
            EdsLine(31, "Ga", "Gallium", "Lβ", 1.125),
            EdsLine(32, "Ge", "Germanium", "Kα", 9.876),
            EdsLine(32, "Ge", "Germanium", "Kβ", 10.982),
            EdsLine(32, "Ge", "Germanium", "Lα", 1.188),
            EdsLine(32, "Ge", "Germanium", "Lβ", 1.218),
            EdsLine(33, "As", "Arsenic", "Kα", 10.532),
            EdsLine(33, "As", "Arsenic", "Kβ", 11.726),
            EdsLine(33, "As", "Arsenic", "Lα", 1.282),
            EdsLine(33, "As", "Arsenic", "Lβ", 1.317),
            EdsLine(34, "Se", "Selenium", "Kα", 11.209),
            EdsLine(34, "Se", "Selenium", "Kβ", 12.496),
            EdsLine(34, "Se", "Selenium", "Lα", 1.379),
            EdsLine(34, "Se", "Selenium", "Lβ", 1.419),
            EdsLine(35, "Br", "Bromine", "Kα", 11.909),
            EdsLine(35, "Br", "Bromine", "Kβ", 13.292),
            EdsLine(35, "Br", "Bromine", "Lα", 1.480),
            EdsLine(35, "Br", "Bromine", "Lβ", 1.526),

            // Period 5 (Lα & Lβ; plus Kα for Rb–Mo when using high-kV SEM/STEM)
            EdsLine(37, "Rb", "Rubidium", "Lα", 1.694),
            EdsLine(37, "Rb", "Rubidium", "Lβ", 1.752),
            EdsLine(38, "Sr", "Strontium", "Lα", 1.806),
            EdsLine(38, "Sr", "Strontium", "Lβ", 1.872),
            EdsLine(39, "Y", "Yttrium", "Lα", 1.922),
            EdsLine(39, "Y", "Yttrium", "Lβ", 1.996),
            EdsLine(40, "Zr", "Zirconium", "Lα", 2.042),
            EdsLine(40, "Zr", "Zirconium", "Lβ", 2.124),
            EdsLine(40, "Zr", "Zirconium", "Kα", 15.747),
            EdsLine(41, "Nb", "Niobium", "Lα", 2.166),
            EdsLine(41, "Nb", "Niobium", "Lβ", 2.257),
            EdsLine(42, "Mo", "Molybdenum", "Lα", 2.293),
            EdsLine(42, "Mo", "Molybdenum", "Lβ", 2.395),
            EdsLine(42, "Mo", "Molybdenum", "Kα", 17.444),
            EdsLine(44, "Ru", "Ruthenium", "Lα", 2.558),
            EdsLine(44, "Ru", "Ruthenium", "Lβ", 2.683),
            EdsLine(45, "Rh", "Rhodium", "Lα", 2.696),
            EdsLine(45, "Rh", "Rhodium", "Lβ", 2.834),
            EdsLine(46, "Pd", "Palladium", "Lα", 2.838),
            EdsLine(46, "Pd", "Palladium", "Lβ", 2.990),
            EdsLine(47, "Ag", "Silver", "Lα", 2.984),
            EdsLine(47, "Ag", "Silver", "Lβ", 3.151),
            EdsLine(48, "Cd", "Cadmium", "Lα", 3.133),
            EdsLine(48, "Cd", "Cadmium", "Lβ", 3.317),
            EdsLine(49, "In", "Indium", "Lα", 3.286),
            EdsLine(49, "In", "Indium", "Lβ", 3.487),
            EdsLine(50, "Sn", "Tin", "Lα", 3.443),
            EdsLine(50, "Sn", "Tin", "Lβ", 3.663),
            EdsLine(51, "Sb", "Antimony", "Lα", 3.604),
            EdsLine(51, "Sb", "Antimony", "Lβ", 3.844),
            EdsLine(52, "Te", "Tellurium", "Lα", 3.769),
            EdsLine(52, "Te", "Tellurium", "Lβ", 4.030),
            EdsLine(53, "I", "Iodine", "Lα", 3.937),
            EdsLine(53, "I", "Iodine", "Lβ", 4.221),

            // Period 6–7 & Actinides (Lα, Lβ, Mα, Mβ)
            EdsLine(55, "Cs", "Cesium", "Lα", 4.286),
            EdsLine(55, "Cs", "Cesium", "Lβ", 4.620),
            EdsLine(56, "Ba", "Barium", "Lα", 4.465),
            EdsLine(56, "Ba", "Barium", "Lβ", 4.828),
            EdsLine(57, "La", "Lanthanum", "Lα", 4.650),
            EdsLine(57, "La", "Lanthanum", "Lβ", 5.042),
            EdsLine(58, "Ce", "Cerium", "Lα", 4.840),
            EdsLine(58, "Ce", "Cerium", "Lβ", 5.262),
            EdsLine(60, "Nd", "Neodymium", "Lα", 5.230),
            EdsLine(60, "Nd", "Neodymium", "Lβ", 5.722),
            EdsLine(64, "Gd", "Gadolinium", "Lα", 6.057),
            EdsLine(64, "Gd", "Gadolinium", "Lβ", 6.713),
            EdsLine(72, "Hf", "Hafnium", "Lα", 7.899),
            EdsLine(72, "Hf", "Hafnium", "Lβ", 9.023),
            EdsLine(72, "Hf", "Hafnium", "Mα", 1.645),
            EdsLine(72, "Hf", "Hafnium", "Mβ", 1.700),
            EdsLine(73, "Ta", "Tantalum", "Lα", 8.146),
            EdsLine(73, "Ta", "Tantalum", "Lβ", 9.343),
            EdsLine(73, "Ta", "Tantalum", "Mα", 1.710),
            EdsLine(73, "Ta", "Tantalum", "Mβ", 1.766),
            EdsLine(74, "W", "Tungsten", "Lα", 8.398),
            EdsLine(74, "W", "Tungsten", "Lβ", 9.672),
            EdsLine(74, "W", "Tungsten", "Mα", 1.775),
            EdsLine(74, "W", "Tungsten", "Mβ", 1.835),
            EdsLine(76, "Os", "Osmium", "Lα", 8.911),
            EdsLine(76, "Os", "Osmium", "Lβ", 10.355),
            EdsLine(76, "Os", "Osmium", "Mα", 1.910),
            EdsLine(76, "Os", "Osmium", "Mβ", 1.978),
            EdsLine(77, "Ir", "Iridium", "Lα", 9.175),
            EdsLine(77, "Ir", "Iridium", "Lβ", 10.708),
            EdsLine(77, "Ir", "Iridium", "Mα", 1.980),
            EdsLine(77, "Ir", "Iridium", "Mβ", 2.054),
            EdsLine(78, "Pt", "Platinum", "Lα", 9.442),
            EdsLine(78, "Pt", "Platinum", "Lβ", 11.071),
            EdsLine(78, "Pt", "Platinum", "Mα", 2.049),
            EdsLine(78, "Pt", "Platinum", "Mβ", 2.128),
            EdsLine(79, "Au", "Gold", "Lα", 9.713),
            EdsLine(79, "Au", "Gold", "Lβ", 11.442),
            EdsLine(79, "Au", "Gold", "Mα", 2.122),
            EdsLine(79, "Au", "Gold", "Mβ", 2.204),
            EdsLine(80, "Hg", "Mercury", "Lα", 9.989),
            EdsLine(80, "Hg", "Mercury", "Lβ", 11.823),
            EdsLine(80, "Hg", "Mercury", "Mα", 2.195),
            EdsLine(80, "Hg", "Mercury", "Mβ", 2.282),
            EdsLine(81, "Tl", "Thallium", "Lα", 10.268),
            EdsLine(81, "Tl", "Thallium", "Lβ", 12.213),
            EdsLine(81, "Tl", "Thallium", "Mα", 2.267),
            EdsLine(81, "Tl", "Thallium", "Mβ", 2.362),
            EdsLine(82, "Pb", "Lead", "Lα", 10.551),
            EdsLine(82, "Pb", "Lead", "Lβ", 12.614),
            EdsLine(82, "Pb", "Lead", "Mα", 2.342),
            EdsLine(82, "Pb", "Lead", "Mβ", 2.443),
            EdsLine(83, "Bi", "Bismuth", "Lα", 10.839),
            EdsLine(83, "Bi", "Bismuth", "Lβ", 13.023),
            EdsLine(83, "Bi", "Bismuth", "Mα", 2.419),
            EdsLine(83, "Bi", "Bismuth", "Mβ", 2.526),
            EdsLine(90, "Th", "Thorium", "Lα", 12.968),
            EdsLine(90, "Th", "Thorium", "Lβ", 16.202),
            EdsLine(90, "Th", "Thorium", "Mα", 2.996),
            EdsLine(90, "Th", "Thorium", "Mβ", 3.146),
            EdsLine(92, "U", "Uranium", "Lα", 13.615),
            EdsLine(92, "U", "Uranium", "Lβ", 17.220),
            EdsLine(92, "U", "Uranium", "Mα", 3.171),
            EdsLine(92, "U", "Uranium", "Mβ", 3.337)
        )
    }
}
