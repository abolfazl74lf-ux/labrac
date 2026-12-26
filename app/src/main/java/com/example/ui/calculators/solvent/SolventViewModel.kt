package com.example.ui.calculators.solvent

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class SolventViewModel : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedSort = MutableStateFlow(SolventSortOption.NAME)
    val selectedSort: StateFlow<SolventSortOption> = _selectedSort.asStateFlow()

    private val _selectedClassFilter = MutableStateFlow<SolventClass?>(null)
    val selectedClassFilter: StateFlow<SolventClass?> = _selectedClassFilter.asStateFlow()

    private val _solventA = MutableStateFlow<Solvent?>(solventList.firstOrNull { it.name == "Ethyl Acetate" })
    val solventA: StateFlow<Solvent?> = _solventA.asStateFlow()

    private val _solventB = MutableStateFlow<Solvent?>(solventList.firstOrNull { it.name == "Water" })
    val solventB: StateFlow<Solvent?> = _solventB.asStateFlow()

    val solvents: List<Solvent> = solventList

    fun updateSearchQuery(query: String) {
        _searchQuery.update { query }
    }

    fun selectSort(option: SolventSortOption) {
        _selectedSort.update { option }
    }

    fun selectClassFilter(solventClass: SolventClass?) {
        _selectedClassFilter.update { solventClass }
    }

    fun setSolventA(solvent: Solvent?) {
        _solventA.update { solvent }
    }

    fun setSolventB(solvent: Solvent?) {
        _solventB.update { solvent }
    }

    fun swapSolvents() {
        val currentA = _solventA.value
        val currentB = _solventB.value
        _solventA.value = currentB
        _solventB.value = currentA
    }

    fun filterAndSort(
        query: String,
        classFilter: SolventClass?,
        sortOption: SolventSortOption
    ): List<Solvent> {
        val filtered = solvents.filter { solvent ->
            val matchesClass = classFilter == null || solvent.solventClass == classFilter
            matchesClass && solvent.matchesQuery(query)
        }
        return when (sortOption) {
            SolventSortOption.NAME -> filtered.sortedBy { it.name }
            SolventSortOption.POLARITY -> filtered.sortedWith(
                compareBy<Solvent> { it.polarityIndex == null }
                    .thenByDescending { it.polarityIndex ?: Double.MIN_VALUE }
                    .thenBy { it.name }
            )
            SolventSortOption.BOILING_POINT -> filtered.sortedWith(
                compareBy<Solvent> { it.boilingPoint == null }
                    .thenBy { it.boilingPoint ?: Int.MAX_VALUE }
                    .thenBy { it.name }
            )
            SolventSortOption.DENSITY -> filtered.sortedWith(
                compareBy<Solvent> { it.density }.thenBy { it.name }
            )
            SolventSortOption.UV_CUTOFF -> filtered.sortedWith(
                compareBy<Solvent> { it.uvCutoff == null }
                    .thenBy { it.uvCutoff ?: Int.MAX_VALUE }
                    .thenBy { it.name }
            )
        }
    }

    fun getMiscibilityStatus(solvent1: Solvent?, solvent2: Solvent?): MiscibilityStatus? {
        if (solvent1 == null || solvent2 == null) return null
        if (solvent1.name == solvent2.name) return MiscibilityStatus.MISCIBLE

        val pair1 = solvent1.name to solvent2.name
        val pair2 = solvent2.name to solvent1.name

        return when {
            pair1 in immisciblePairs || pair2 in immisciblePairs -> MiscibilityStatus.IMMISCIBLE
            pair1 in partiallyMisciblePairs || pair2 in partiallyMisciblePairs -> MiscibilityStatus.PARTIALLY_MISCIBLE
            else -> MiscibilityStatus.MISCIBLE
        }
    }

    fun isMiscible(solvent1: Solvent?, solvent2: Solvent?): Boolean? =
        getMiscibilityStatus(solvent1, solvent2)?.let { it == MiscibilityStatus.MISCIBLE }

    fun getAzeotropeInfo(solvent1: Solvent?, solvent2: Solvent?): AzeotropeInfo? {
        if (solvent1 == null || solvent2 == null || solvent1.name == solvent2.name) return null
        val key = if (solvent1.name < solvent2.name) {
            solvent1.name to solvent2.name
        } else {
            solvent2.name to solvent1.name
        }
        return binaryAzeotropes[key]
    }

    companion object {
        val solventList: List<Solvent> = listOf(
            Solvent(
                name = "Acetic Acid", polarityIndex = 6.2, refractiveIndex = 1.372,
                uvCutoff = 230, boilingPoint = 118, viscosity = 1.26, waterSolubility = 100.0,
                density = 1.049, dielectricConstant = 6.15, meltingPoint = 16.6,
                solventClass = SolventClass.POLAR_PROTIC,
                aliases = listOf("AcOH", "HOAc", "Ethanoic Acid"),
                safetyTag = SolventSafetyTag.RECOMMENDED
            ),
            Solvent(
                name = "Acetone", polarityIndex = 5.1, refractiveIndex = 1.359,
                uvCutoff = 330, boilingPoint = 56, viscosity = 0.32, waterSolubility = 100.0,
                density = 0.784, dielectricConstant = 20.7, meltingPoint = -94.7,
                solventClass = SolventClass.POLAR_APROTIC,
                aliases = listOf("Me₂CO", "Propanone", "DMK"),
                safetyTag = SolventSafetyTag.RECOMMENDED
            ),
            Solvent(
                name = "Acetonitrile", polarityIndex = 5.8, refractiveIndex = 1.344,
                uvCutoff = 190, boilingPoint = 82, viscosity = 0.37, waterSolubility = 100.0,
                density = 0.786, dielectricConstant = 37.5, meltingPoint = -45.0,
                solventClass = SolventClass.POLAR_APROTIC,
                aliases = listOf("MeCN", "ACN", "CH₃CN"),
                safetyTag = SolventSafetyTag.CAUTION
            ),
            Solvent(
                name = "Benzene", polarityIndex = 2.7, refractiveIndex = 1.501,
                uvCutoff = 280, boilingPoint = 80, viscosity = 0.65, waterSolubility = 0.18,
                density = 0.876, dielectricConstant = 2.27, meltingPoint = 5.5,
                solventClass = SolventClass.NON_POLAR,
                aliases = listOf("PhH", "C₆H₆"),
                safetyTag = SolventSafetyTag.HAZARDOUS
            ),
            Solvent(
                name = "n-Butanol", polarityIndex = 4.0, refractiveIndex = 1.394,
                uvCutoff = 254, boilingPoint = 125, viscosity = 0.73, waterSolubility = 0.43,
                density = 0.810, dielectricConstant = 17.5, meltingPoint = -89.5,
                solventClass = SolventClass.POLAR_PROTIC,
                aliases = listOf("n-BuOH", "1-Butanol", "BuOH"),
                safetyTag = SolventSafetyTag.RECOMMENDED
            ),
            Solvent(
                name = "Butyl Acetate", polarityIndex = 3.9, refractiveIndex = 1.399,
                uvCutoff = 215, boilingPoint = 118, viscosity = 2.98, waterSolubility = 7.81,
                density = 0.882, dielectricConstant = 5.01, meltingPoint = -77.9,
                solventClass = SolventClass.POLAR_APROTIC,
                aliases = listOf("BuOAc", "n-BuOAc"),
                safetyTag = SolventSafetyTag.RECOMMENDED
            ),
            Solvent(
                name = "Carbon Tetrachloride", polarityIndex = 1.6, refractiveIndex = 1.466,
                uvCutoff = 263, boilingPoint = 77, viscosity = 0.97, waterSolubility = 0.08,
                density = 1.594, dielectricConstant = 2.24, meltingPoint = -22.9,
                solventClass = SolventClass.NON_POLAR,
                aliases = listOf("CCl₄", "Tetrachloromethane"),
                safetyTag = SolventSafetyTag.HAZARDOUS
            ),
            Solvent(
                name = "Chloroform", polarityIndex = 4.1, refractiveIndex = 1.446,
                uvCutoff = 245, boilingPoint = 61, viscosity = 0.57, waterSolubility = 0.815,
                density = 1.483, dielectricConstant = 4.81, meltingPoint = -63.5,
                solventClass = SolventClass.NON_POLAR,
                aliases = listOf("CHCl₃", "Trichloromethane"),
                safetyTag = SolventSafetyTag.HAZARDOUS
            ),
            Solvent(
                name = "Cyclohexane", polarityIndex = 0.2, refractiveIndex = 1.426,
                uvCutoff = 200, boilingPoint = 81, viscosity = 1.00, waterSolubility = 0.01,
                density = 0.779, dielectricConstant = 2.02, meltingPoint = 6.5,
                solventClass = SolventClass.NON_POLAR,
                aliases = listOf("CyH", "c-Hex", "C₆H₁₂"),
                safetyTag = SolventSafetyTag.CAUTION
            ),
            Solvent(
                name = "1,2-Dichloroethane", polarityIndex = 3.5, refractiveIndex = 1.444,
                uvCutoff = 225, boilingPoint = 84, viscosity = 0.79, waterSolubility = 0.81,
                density = 1.253, dielectricConstant = 10.36, meltingPoint = -35.7,
                solventClass = SolventClass.POLAR_APROTIC,
                aliases = listOf("DCE", "EDC"),
                safetyTag = SolventSafetyTag.HAZARDOUS
            ),
            Solvent(
                name = "Dichloromethane", polarityIndex = 3.1, refractiveIndex = 1.424,
                uvCutoff = 235, boilingPoint = 41, viscosity = 0.44, waterSolubility = 1.6,
                density = 1.326, dielectricConstant = 8.93, meltingPoint = -96.7,
                solventClass = SolventClass.POLAR_APROTIC,
                aliases = listOf("DCM", "CH₂Cl₂", "Methylene Chloride"),
                safetyTag = SolventSafetyTag.HAZARDOUS
            ),
            Solvent(
                name = "Dimethylformamide", polarityIndex = 6.4, refractiveIndex = 1.431,
                uvCutoff = 268, boilingPoint = 155, viscosity = 0.92, waterSolubility = 100.0,
                density = 0.944, dielectricConstant = 36.7, meltingPoint = -60.5,
                solventClass = SolventClass.POLAR_APROTIC,
                aliases = listOf("DMF", "N,N-Dimethylformamide"),
                safetyTag = SolventSafetyTag.HAZARDOUS
            ),
            Solvent(
                name = "Dimethyl Sulfoxide", polarityIndex = 7.2, refractiveIndex = 1.478,
                uvCutoff = 268, boilingPoint = 189, viscosity = 2.00, waterSolubility = 100.0,
                density = 1.100, dielectricConstant = 46.7, meltingPoint = 18.5,
                solventClass = SolventClass.POLAR_APROTIC,
                aliases = listOf("DMSO", "Me₂SO"),
                safetyTag = SolventSafetyTag.CAUTION
            ),
            Solvent(
                name = "Dioxane", polarityIndex = 4.8, refractiveIndex = 1.422,
                uvCutoff = 215, boilingPoint = 101, viscosity = 1.54, waterSolubility = 100.0,
                density = 1.033, dielectricConstant = 2.25, meltingPoint = 11.8,
                solventClass = SolventClass.NON_POLAR,
                aliases = listOf("1,4-Dioxane"),
                safetyTag = SolventSafetyTag.HAZARDOUS
            ),
            Solvent(
                name = "Ethanol", polarityIndex = 5.2, refractiveIndex = 1.360,
                uvCutoff = 210, boilingPoint = 78, viscosity = 1.20, waterSolubility = 100.0,
                density = 0.789, dielectricConstant = 24.5, meltingPoint = -114.1,
                solventClass = SolventClass.POLAR_PROTIC,
                aliases = listOf("EtOH", "C₂H₅OH", "Ethyl Alcohol"),
                safetyTag = SolventSafetyTag.RECOMMENDED
            ),
            Solvent(
                name = "Ethyl Acetate", polarityIndex = 4.4, refractiveIndex = 1.372,
                uvCutoff = 260, boilingPoint = 77, viscosity = 0.45, waterSolubility = 8.7,
                density = 0.902, dielectricConstant = 6.02, meltingPoint = -83.6,
                solventClass = SolventClass.POLAR_APROTIC,
                aliases = listOf("EtOAc", "EA", "AcOEt"),
                safetyTag = SolventSafetyTag.RECOMMENDED
            ),
            Solvent(
                name = "Di-Ethyl Ether", polarityIndex = 2.8, refractiveIndex = 1.353,
                uvCutoff = 220, boilingPoint = 35, viscosity = 0.32, waterSolubility = 6.89,
                density = 0.713, dielectricConstant = 4.33, meltingPoint = -116.3,
                solventClass = SolventClass.NON_POLAR,
                aliases = listOf("Et₂O", "Et2O", "Diethyl Ether", "Ether"),
                safetyTag = SolventSafetyTag.CAUTION
            ),
            Solvent(
                name = "Heptane", polarityIndex = 0.0, refractiveIndex = 1.387,
                uvCutoff = 200, boilingPoint = 98, viscosity = 0.39, waterSolubility = 0.0003,
                density = 0.684, dielectricConstant = 1.92, meltingPoint = -90.6,
                solventClass = SolventClass.NON_POLAR,
                aliases = listOf("Hep", "n-Heptane", "C₇H₁₆"),
                safetyTag = SolventSafetyTag.CAUTION
            ),
            Solvent(
                name = "Hexane", polarityIndex = 0.0, refractiveIndex = 1.375,
                uvCutoff = 200, boilingPoint = 69, viscosity = 0.33, waterSolubility = 0.001,
                density = 0.659, dielectricConstant = 1.88, meltingPoint = -95.3,
                solventClass = SolventClass.NON_POLAR,
                aliases = listOf("Hex", "n-Hexane", "Hexanes", "C₆H₁₄"),
                safetyTag = SolventSafetyTag.HAZARDOUS
            ),
            Solvent(
                name = "Methanol", polarityIndex = 5.1, refractiveIndex = 1.329,
                uvCutoff = 205, boilingPoint = 65, viscosity = 0.60, waterSolubility = 100.0,
                density = 0.792, dielectricConstant = 32.7, meltingPoint = -97.6,
                solventClass = SolventClass.POLAR_PROTIC,
                aliases = listOf("MeOH", "CH₃OH", "Methyl Alcohol"),
                safetyTag = SolventSafetyTag.RECOMMENDED
            ),
            Solvent(
                name = "Methyl-t-Butyl Ether", polarityIndex = 2.5, refractiveIndex = 1.369,
                uvCutoff = 210, boilingPoint = 55, viscosity = 0.27, waterSolubility = 4.8,
                density = 0.740, dielectricConstant = 4.50, meltingPoint = -109.0,
                solventClass = SolventClass.NON_POLAR,
                aliases = listOf("MTBE", "TBME"),
                safetyTag = SolventSafetyTag.CAUTION
            ),
            Solvent(
                name = "Methyl Ethyl Ketone", polarityIndex = 4.7, refractiveIndex = 1.379,
                uvCutoff = 329, boilingPoint = 80, viscosity = 0.45, waterSolubility = 24.0,
                density = 0.805, dielectricConstant = 18.5, meltingPoint = -86.0,
                solventClass = SolventClass.POLAR_APROTIC,
                aliases = listOf("MEK", "2-Butanone", "Butanone"),
                safetyTag = SolventSafetyTag.RECOMMENDED
            ),
            Solvent(
                name = "Pentane", polarityIndex = 0.0, refractiveIndex = 1.358,
                uvCutoff = 200, boilingPoint = 36, viscosity = 0.23, waterSolubility = 0.004,
                density = 0.626, dielectricConstant = 1.84, meltingPoint = -129.7,
                solventClass = SolventClass.NON_POLAR,
                aliases = listOf("n-Pentane", "C₅H₁₂"),
                safetyTag = SolventSafetyTag.CAUTION
            ),
            Solvent(
                name = "n-Propanol", polarityIndex = 4.0, refractiveIndex = 1.384,
                uvCutoff = 210, boilingPoint = 97, viscosity = 2.27, waterSolubility = 100.0,
                density = 0.803, dielectricConstant = 20.1, meltingPoint = -126.1,
                solventClass = SolventClass.POLAR_PROTIC,
                aliases = listOf("n-PrOH", "1-Propanol", "PrOH"),
                safetyTag = SolventSafetyTag.RECOMMENDED
            ),
            Solvent(
                name = "Iso-Propanol", polarityIndex = 3.9, refractiveIndex = 1.377,
                uvCutoff = 210, boilingPoint = 82, viscosity = 2.30, waterSolubility = 100.0,
                density = 0.786, dielectricConstant = 19.9, meltingPoint = -89.5,
                solventClass = SolventClass.POLAR_PROTIC,
                aliases = listOf("IPA", "i-PrOH", "2-Propanol", "Isopropanol"),
                safetyTag = SolventSafetyTag.RECOMMENDED
            ),
            Solvent(
                name = "Di-Iso-Propyl Ether", polarityIndex = 2.2, refractiveIndex = 1.368,
                uvCutoff = 220, boilingPoint = 68, viscosity = 0.37, waterSolubility = null,
                density = 0.725, dielectricConstant = 3.88, meltingPoint = -85.5,
                solventClass = SolventClass.NON_POLAR,
                aliases = listOf("DIPE", "i-Pr₂O", "Isopropyl Ether"),
                safetyTag = SolventSafetyTag.CAUTION
            ),
            Solvent(
                name = "Tetrahydrofuran", polarityIndex = 4.0, refractiveIndex = 1.407,
                uvCutoff = 215, boilingPoint = 65, viscosity = 0.55, waterSolubility = 100.0,
                density = 0.889, dielectricConstant = 7.58, meltingPoint = -108.4,
                solventClass = SolventClass.POLAR_APROTIC,
                aliases = listOf("THF", "Oxolane"),
                safetyTag = SolventSafetyTag.CAUTION
            ),
            Solvent(
                name = "Toluene", polarityIndex = 2.4, refractiveIndex = 1.496,
                uvCutoff = 285, boilingPoint = 111, viscosity = 0.59, waterSolubility = 0.051,
                density = 0.867, dielectricConstant = 2.38, meltingPoint = -95.0,
                solventClass = SolventClass.NON_POLAR,
                aliases = listOf("PhMe", "Tol", "MePh"),
                safetyTag = SolventSafetyTag.CAUTION
            ),
            Solvent(
                name = "Trichloroethylene", polarityIndex = 1.0, refractiveIndex = 1.477,
                uvCutoff = 273, boilingPoint = 87, viscosity = 0.57, waterSolubility = 0.11,
                density = 1.464, dielectricConstant = 3.42, meltingPoint = -84.8,
                solventClass = SolventClass.NON_POLAR,
                aliases = listOf("TCE", "Trichlorethylene"),
                safetyTag = SolventSafetyTag.HAZARDOUS
            ),
            Solvent(
                name = "Water", polarityIndex = 9.0, refractiveIndex = 1.333,
                uvCutoff = 200, boilingPoint = 100, viscosity = 1.00, waterSolubility = 100.0,
                density = 0.998, dielectricConstant = 80.1, meltingPoint = 0.0,
                solventClass = SolventClass.POLAR_PROTIC,
                aliases = listOf("H₂O", "H2O", "Aqua", "DI Water"),
                safetyTag = SolventSafetyTag.RECOMMENDED
            ),
            Solvent(
                name = "Xylene", polarityIndex = 2.5, refractiveIndex = 1.500,
                uvCutoff = 290, boilingPoint = 139, viscosity = 0.61, waterSolubility = 0.018,
                density = 0.864, dielectricConstant = 2.38, meltingPoint = -25.0,
                solventClass = SolventClass.NON_POLAR,
                aliases = listOf("Xylenes", "Dimethylbenzene"),
                safetyTag = SolventSafetyTag.CAUTION
            )
        ).sortedBy { it.name }

        val immisciblePairs: Set<Pair<String, String>> = setOf(
            // Water & Aliphatics
            "Water" to "Cyclohexane",
            "Water" to "Heptane",
            "Water" to "Hexane",
            "Water" to "Pentane",

            // Water & Aromatics
            "Water" to "Benzene",
            "Water" to "Toluene",
            "Water" to "Xylene",

            // Water & Chlorinated
            "Water" to "Carbon Tetrachloride",
            "Water" to "Chloroform",
            "Water" to "1,2-Dichloroethane",
            "Water" to "Dichloromethane",
            "Water" to "Trichloroethylene",

            // Water & Ethers
            "Water" to "Di-Ethyl Ether",
            "Water" to "Di-Iso-Propyl Ether",
            "Water" to "Methyl-t-Butyl Ether",

            // Water & Esters / Higher Alcohols
            "Water" to "Butyl Acetate",
            "Water" to "Ethyl Acetate",
            "Water" to "n-Butanol",

            // Methanol & Aliphatics
            "Methanol" to "Cyclohexane",
            "Methanol" to "Heptane",
            "Methanol" to "Hexane",
            "Methanol" to "Pentane",

            // Acetonitrile & Aliphatics
            "Acetonitrile" to "Cyclohexane",
            "Acetonitrile" to "Heptane",
            "Acetonitrile" to "Hexane",
            "Acetonitrile" to "Pentane",

            // DMSO & Aliphatics / Ethers
            "Dimethyl Sulfoxide" to "Cyclohexane",
            "Dimethyl Sulfoxide" to "Heptane",
            "Dimethyl Sulfoxide" to "Hexane",
            "Dimethyl Sulfoxide" to "Pentane",
            "Dimethyl Sulfoxide" to "Di-Ethyl Ether",
            "Dimethyl Sulfoxide" to "Di-Iso-Propyl Ether",

            // DMF & Aliphatics
            "Dimethylformamide" to "Cyclohexane",
            "Dimethylformamide" to "Heptane",
            "Dimethylformamide" to "Hexane",
            "Dimethylformamide" to "Pentane"
        )

        val partiallyMisciblePairs: Set<Pair<String, String>> = setOf(
            "Water" to "Methyl Ethyl Ketone"
        )

        // Keys MUST be sorted alphabetically (first < second)
        val binaryAzeotropes: Map<Pair<String, String>, AzeotropeInfo> = mapOf(
            ("Ethanol" to "Water") to AzeotropeInfo("95.6 wt% EtOH / 4.4 wt% Water", 78.2),
            ("Iso-Propanol" to "Water") to AzeotropeInfo("87.9 wt% IPA / 12.1 wt% Water", 80.3),
            ("Water" to "n-Propanol") to AzeotropeInfo("71.7 wt% n-PrOH / 28.3 wt% Water", 87.7),
            ("Water" to "n-Butanol") to AzeotropeInfo("55.5 wt% n-BuOH / 44.5 wt% Water", 92.7, isHeteroazeotrope = true),
            ("Acetonitrile" to "Water") to AzeotropeInfo("83.7 wt% MeCN / 16.3 wt% Water", 76.5),
            ("Tetrahydrofuran" to "Water") to AzeotropeInfo("94.7 wt% THF / 5.3 wt% Water", 63.9),
            ("Dioxane" to "Water") to AzeotropeInfo("81.6 wt% Dioxane / 18.4 wt% Water", 87.8),
            ("Ethyl Acetate" to "Water") to AzeotropeInfo("91.9 wt% EtOAc / 8.1 wt% Water", 70.4, isHeteroazeotrope = true),
            ("Butyl Acetate" to "Water") to AzeotropeInfo("73.3 wt% BuOAc / 26.7 wt% Water", 90.2, isHeteroazeotrope = true),
            ("Methyl Ethyl Ketone" to "Water") to AzeotropeInfo("88.7 wt% MEK / 11.3 wt% Water", 73.4, isHeteroazeotrope = true),
            ("Toluene" to "Water") to AzeotropeInfo("79.8 wt% Toluene / 20.2 wt% Water", 84.1, isHeteroazeotrope = true),
            ("Benzene" to "Water") to AzeotropeInfo("91.2 wt% Benzene / 8.8 wt% Water", 69.3, isHeteroazeotrope = true),
            ("Water" to "Xylene") to AzeotropeInfo("~60 wt% Xylene / ~40 wt% Water", 94.5, isHeteroazeotrope = true),
            ("Cyclohexane" to "Water") to AzeotropeInfo("91.6 wt% Cyclohexane / 8.4 wt% Water", 69.8, isHeteroazeotrope = true),
            ("Heptane" to "Water") to AzeotropeInfo("87.1 wt% Heptane / 12.9 wt% Water", 79.2, isHeteroazeotrope = true),
            ("Hexane" to "Water") to AzeotropeInfo("94.4 wt% Hexane / 5.6 wt% Water", 61.6, isHeteroazeotrope = true),
            ("Dichloromethane" to "Water") to AzeotropeInfo("98.5 wt% DCM / 1.5 wt% Water", 38.8, isHeteroazeotrope = true),
            ("Chloroform" to "Water") to AzeotropeInfo("97.2 wt% CHCl₃ / 2.8 wt% Water", 56.1, isHeteroazeotrope = true),
            ("Carbon Tetrachloride" to "Water") to AzeotropeInfo("95.9 wt% CCl₄ / 4.1 wt% Water", 66.0, isHeteroazeotrope = true),
            ("1,2-Dichloroethane" to "Water") to AzeotropeInfo("91.8 wt% DCE / 8.2 wt% Water", 71.6, isHeteroazeotrope = true),
            ("Trichloroethylene" to "Water") to AzeotropeInfo("94.6 wt% TCE / 5.4 wt% Water", 73.1, isHeteroazeotrope = true),
            ("Di-Ethyl Ether" to "Water") to AzeotropeInfo("98.7 wt% Et₂O / 1.3 wt% Water", 34.2, isHeteroazeotrope = true),
            ("Methyl-t-Butyl Ether" to "Water") to AzeotropeInfo("96.0 wt% MTBE / 4.0 wt% Water", 52.6, isHeteroazeotrope = true),
            ("Di-Iso-Propyl Ether" to "Water") to AzeotropeInfo("95.5 wt% DIPE / 4.5 wt% Water", 62.2, isHeteroazeotrope = true),
            ("Benzene" to "Ethanol") to AzeotropeInfo("32.4 wt% EtOH / 67.6 wt% Benzene", 68.2),
            ("Ethanol" to "Toluene") to AzeotropeInfo("68.0 wt% EtOH / 32.0 wt% Toluene", 76.7),
            ("Cyclohexane" to "Ethanol") to AzeotropeInfo("30.5 wt% EtOH / 69.5 wt% Cyclohexane", 64.9),
            ("Ethanol" to "Ethyl Acetate") to AzeotropeInfo("30.8 wt% EtOH / 69.2 wt% EtOAc", 71.8),
            ("Chloroform" to "Methanol") to AzeotropeInfo("12.6 wt% MeOH / 87.4 wt% CHCl₃", 53.5),
            ("Acetone" to "Methanol") to AzeotropeInfo("12.1 wt% MeOH / 87.9 wt% Acetone", 55.7),
            ("Methanol" to "Toluene") to AzeotropeInfo("72.4 wt% MeOH / 27.6 wt% Toluene", 63.7),
            ("Benzene" to "Methanol") to AzeotropeInfo("39.1 wt% MeOH / 60.9 wt% Benzene", 58.3),
            ("Hexane" to "Methanol") to AzeotropeInfo("27.0 wt% MeOH / 73.0 wt% Hexane", 49.5),
            ("Cyclohexane" to "Methanol") to AzeotropeInfo("37.2 wt% MeOH / 62.8 wt% Cyclohexane", 54.2),
            ("Dichloromethane" to "Methanol") to AzeotropeInfo("7.3 wt% MeOH / 92.7 wt% DCM", 37.8),
            ("Acetone" to "Chloroform") to AzeotropeInfo("20.0 wt% Acetone / 80.0 wt% CHCl₃", 64.7, isMaxBoiling = true),
            ("Acetone" to "Hexane") to AzeotropeInfo("59.0 wt% Acetone / 41.0 wt% Hexane", 49.8),
            ("Acetonitrile" to "Toluene") to AzeotropeInfo("81.0 wt% MeCN / 19.0 wt% Toluene", 81.1),
            ("Acetonitrile" to "Benzene") to AzeotropeInfo("34.0 wt% MeCN / 66.0 wt% Benzene", 73.0),
            ("Acetonitrile" to "Ethanol") to AzeotropeInfo("44.0 wt% MeCN / 56.0 wt% EtOH", 72.5),
            ("Hexane" to "Tetrahydrofuran") to AzeotropeInfo("53.5 wt% THF / 46.5 wt% Hexane", 63.0)
        )
    }
}
