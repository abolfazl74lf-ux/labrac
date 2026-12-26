package com.example.ui.calculators.solvent

import kotlin.math.abs

enum class SolventClass(val displayName: String, val shortLabel: String) {
    NON_POLAR("Non-Polar", "Non-Polar"),
    POLAR_APROTIC("Polar Aprotic", "Polar Aprotic"),
    POLAR_PROTIC("Polar Protic", "Polar Protic")
}

enum class SolventSafetyTag(val label: String) {
    RECOMMENDED("Recommended"),
    CAUTION("Caution"),
    HAZARDOUS("Hazardous")
}

enum class SolventSortOption(val label: String) {
    NAME("A–Z"),
    POLARITY("Polarity"),
    BOILING_POINT("Boiling Point"),
    DENSITY("Density"),
    UV_CUTOFF("UV Cutoff")
}

enum class MiscibilityStatus {
    MISCIBLE,
    PARTIALLY_MISCIBLE,
    IMMISCIBLE
}

data class AzeotropeInfo(
    val composition: String,
    val boilingPointC: Double,
    val isHeteroazeotrope: Boolean = false,
    val isMaxBoiling: Boolean = false
)

data class ExtractionLayers(
    val topLayer: Solvent,
    val bottomLayer: Solvent,
    val densityDiff: Double,
    val isEmulsionRisk: Boolean
)

data class Solvent(
    val name: String,
    val polarityIndex: Double?,
    val refractiveIndex: Double?,
    val uvCutoff: Int?,
    val boilingPoint: Int?,
    val viscosity: Double?,
    val waterSolubility: Double?,
    val density: Double,
    val dielectricConstant: Double,
    val meltingPoint: Double,
    val solventClass: SolventClass,
    val aliases: List<String> = emptyList(),
    val safetyTag: SolventSafetyTag = SolventSafetyTag.CAUTION
) {
    val primaryAlias: String?
        get() = aliases.firstOrNull()

    fun matchesQuery(rawQuery: String): Boolean {
        val q = rawQuery.trim()
        if (q.isEmpty()) return true
        return name.contains(q, ignoreCase = true) ||
            solventClass.displayName.contains(q, ignoreCase = true) ||
            safetyTag.label.contains(q, ignoreCase = true) ||
            aliases.any { it.contains(q, ignoreCase = true) }
    }
}

fun computeExtractionLayers(solventA: Solvent, solventB: Solvent): ExtractionLayers {
    val (top, bottom) = if (solventA.density <= solventB.density) {
        solventA to solventB
    } else {
        solventB to solventA
    }
    val diff = abs(bottom.density - top.density)
    return ExtractionLayers(
        topLayer = top,
        bottomLayer = bottom,
        densityDiff = diff,
        isEmulsionRisk = diff < 0.05
    )
}
