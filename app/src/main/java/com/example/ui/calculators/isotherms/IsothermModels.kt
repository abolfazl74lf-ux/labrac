package com.example.ui.calculators.isotherms

import java.util.Locale
import java.util.UUID
import kotlin.math.abs

enum class IsothermTab(val title: String) {
    DATA("Data"),
    FIT_AIC("Fit & AIC"),
    PARAMS_THERMO("Params & Thermo")
}

enum class IsothermInputMode(val chipLabel: String, val badgeLabel: String) {
    BATCH("Batch Lab (C₀, Ce → qe)", "Batch C₀/Ce"),
    DIRECT("Direct (Ce, qe)", "Direct Ce/qe")
}

enum class IsothermConcUnit(val label: String) {
    MG_L("mg/L"),
    MMOL_L("mmol/L"),
    MOL_L("mol/L")
}

enum class IsothermCapacityUnit(val label: String) {
    MG_G("mg/g"),
    MMOL_G("mmol/g")
}

enum class IsothermVolumeUnit(val label: String) {
    ML("mL"),
    L("L");

    fun toLiters(value: Double): Double = when (this) {
        ML -> value / 1000.0
        L -> value
    }
}

enum class IsothermMassUnit(val label: String) {
    MG("mg"),
    G("g");

    fun toGrams(value: Double): Double = when (this) {
        MG -> value / 1000.0
        G -> value
    }
}

enum class IsothermTempUnit(val label: String) {
    CELSIUS("°C"),
    KELVIN("K");

    fun toCelsius(value: Double): Double = when (this) {
        CELSIUS -> value
        KELVIN -> value - 273.15
    }

    fun toKelvin(value: Double): Double = when (this) {
        CELSIUS -> value + 273.15
        KELVIN -> value
    }

    fun fromKelvin(kelvin: Double): Double = when (this) {
        CELSIUS -> kelvin - 273.15
        KELVIN -> kelvin
    }
}

data class AdsorbatePreset(
    val id: String,
    val label: String,
    val molarMassGmol: Double?,
    val isCustom: Boolean = false
)

val ADSORBATE_PRESETS = listOf(
    AdsorbatePreset("mb", "Methylene Blue", 319.85),
    AdsorbatePreset("cr_dye", "Congo Red", 696.66),
    AdsorbatePreset("pb", "Pb²⁺", 207.2),
    AdsorbatePreset("cu", "Cu²⁺", 63.55),
    AdsorbatePreset("cr6", "Cr(VI)", 52.0),
    AdsorbatePreset("phenol", "Phenol", 94.11),
    AdsorbatePreset("custom", "Custom", null, isCustom = true)
)

data class IsothermDataRow(
    val id: String = UUID.randomUUID().toString(),
    val c0Text: String = "",
    val ceText: String = "",
    val qeText: String = ""
)

data class IsothermExperiment(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val notes: String = "",
    val inputMode: String = IsothermInputMode.BATCH.name,
    val volumeText: String = "50",
    val volumeUnit: String = IsothermVolumeUnit.ML.name,
    val massText: String = "25",
    val massUnit: String = IsothermMassUnit.MG.name,
    val concUnit: String = IsothermConcUnit.MG_L.name,
    val capacityUnit: String = IsothermCapacityUnit.MG_G.name,
    val tempText: String = "25",
    val tempUnit: String = IsothermTempUnit.CELSIUS.name,
    val molarMassText: String = "319.85",
    val adsorbatePresetId: String = "mb",
    val rows: List<IsothermDataRow> = emptyList(),
    val bestModelSummary: String? = null,
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    fun inputModeEnum(): IsothermInputMode =
        IsothermInputMode.entries.firstOrNull { it.name == inputMode } ?: IsothermInputMode.BATCH

    fun volumeUnitEnum(): IsothermVolumeUnit =
        IsothermVolumeUnit.entries.firstOrNull { it.name == volumeUnit } ?: IsothermVolumeUnit.ML

    fun massUnitEnum(): IsothermMassUnit =
        IsothermMassUnit.entries.firstOrNull { it.name == massUnit } ?: IsothermMassUnit.MG

    fun concUnitEnum(): IsothermConcUnit =
        IsothermConcUnit.entries.firstOrNull { it.name == concUnit } ?: IsothermConcUnit.MG_L

    fun capacityUnitEnum(): IsothermCapacityUnit =
        IsothermCapacityUnit.entries.firstOrNull { it.name == capacityUnit } ?: IsothermCapacityUnit.MG_G

    fun tempUnitEnum(): IsothermTempUnit =
        IsothermTempUnit.entries.firstOrNull { it.name == tempUnit } ?: IsothermTempUnit.CELSIUS

    fun temperatureDisplay(): String {
        val t = IsothermMath.parseDouble(tempText) ?: return "—"
        return "${IsothermMath.formatCompact(t, 1)} ${tempUnitEnum().label}"
    }
}

data class ComputedIsothermPoint(
    val rowId: String,
    val c0: Double?,
    val ce: Double,
    val qe: Double,
    val removalPct: Double?
)

object IsothermMath {

    fun parseDouble(raw: String): Double? {
        val cleaned = raw.trim().replace(',', '.')
        if (cleaned.isEmpty()) return null
        return cleaned.toDoubleOrNull()?.takeIf { it.isFinite() }
    }

    fun formatCompact(value: Double, decimals: Int = 2): String {
        if (!value.isFinite()) return "—"
        val str = String.format(Locale.US, "%.${decimals}f", value)
        return if (str.contains('.')) str.trimEnd('0').trimEnd('.') else str
    }

    /**
     * Converts a concentration difference (C0 - Ce) into mg/L or mmol/L to match capacityUnit.
     */
    private fun deltaCToCapacityBasis(
        deltaC: Double,
        concUnit: IsothermConcUnit,
        capacityUnit: IsothermCapacityUnit,
        molarMassGmol: Double?
    ): Double? {
        val mw = molarMassGmol?.takeIf { it > 0.0 }
        return when (capacityUnit) {
            IsothermCapacityUnit.MG_G -> when (concUnit) {
                IsothermConcUnit.MG_L -> deltaC
                IsothermConcUnit.MMOL_L -> mw?.let { deltaC * it }
                IsothermConcUnit.MOL_L -> mw?.let { deltaC * 1000.0 * it }
            }
            IsothermCapacityUnit.MMOL_G -> when (concUnit) {
                IsothermConcUnit.MMOL_L -> deltaC
                IsothermConcUnit.MOL_L -> deltaC * 1000.0
                IsothermConcUnit.MG_L -> mw?.let { deltaC / it }
            }
        }
    }

    fun computePoint(exp: IsothermExperiment, row: IsothermDataRow): ComputedIsothermPoint? {
        val ce = parseDouble(row.ceText)?.takeIf { it >= 0.0 } ?: return null
        return when (exp.inputModeEnum()) {
            IsothermInputMode.BATCH -> {
                val c0 = parseDouble(row.c0Text)?.takeIf { it > 0.0 } ?: return null
                val volL = parseDouble(exp.volumeText)?.let { exp.volumeUnitEnum().toLiters(it) }?.takeIf { it > 0.0 } ?: return null
                val massG = parseDouble(exp.massText)?.let { exp.massUnitEnum().toGrams(it) }?.takeIf { it > 0.0 } ?: return null
                val mw = parseDouble(exp.molarMassText)
                val deltaC = c0 - ce
                if (deltaC < 0.0) return null
                val deltaBasis = deltaCToCapacityBasis(deltaC, exp.concUnitEnum(), exp.capacityUnitEnum(), mw) ?: return null
                val qe = (deltaBasis * volL) / massG
                val remPct = ((c0 - ce) / c0) * 100.0
                if (!qe.isFinite()) null else ComputedIsothermPoint(row.id, c0, ce, qe, remPct)
            }
            IsothermInputMode.DIRECT -> {
                val qe = parseDouble(row.qeText)?.takeIf { it >= 0.0 } ?: return null
                ComputedIsothermPoint(row.id, null, ce, qe, null)
            }
        }
    }

    fun computeSortedPoints(exp: IsothermExperiment): List<ComputedIsothermPoint> =
        exp.rows.mapNotNull { computePoint(exp, it) }.sortedBy { it.ce }

    fun validPointCount(exp: IsothermExperiment): Int =
        exp.rows.count { computePoint(exp, it) != null }

    fun parseCsvRows(raw: String, mode: IsothermInputMode): List<IsothermDataRow> {
        val out = mutableListOf<IsothermDataRow>()
        raw.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) return@forEach
            val tokens = trimmed.split(Regex("[,;\\t\\s]+")).filter { it.isNotBlank() }
            if (tokens.size < 2) return@forEach
            val a = tokens[0].replace(',', '.').toDoubleOrNull() ?: return@forEach
            val b = tokens[1].replace(',', '.').toDoubleOrNull() ?: return@forEach
            if (!a.isFinite() || !b.isFinite()) return@forEach
            val row = when (mode) {
                IsothermInputMode.BATCH -> IsothermDataRow(
                    c0Text = formatCompact(a, 4),
                    ceText = formatCompact(b, 4)
                )
                IsothermInputMode.DIRECT -> IsothermDataRow(
                    ceText = formatCompact(a, 4),
                    qeText = formatCompact(b, 4)
                )
            }
            out.add(row)
        }
        return out
    }
}

enum class IsothermSampleKind(val title: String, val subtitle: String) {
    MB_HYDROGEL_LANGMUIR(
        "Methylene Blue on Hydrogel",
        "Langmuir Monolayer · Batch C₀/Ce · 25 °C"
    ),
    PB_ACTIVATED_CARBON_FREUNDLICH(
        "Heavy Metal on Activated Carbon",
        "Freundlich / Sips · Direct Ce/qe · 25 °C"
    ),
    CONGO_RED_MOF_DR(
        "Dye Chemisorption on MOF",
        "Redlich–Peterson / D–R · Batch C₀/Ce · 35 °C"
    )
}

object IsothermSampleDatasets {

    fun createSample(kind: IsothermSampleKind, existingId: String? = null): IsothermExperiment {
        val id = existingId ?: UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        return when (kind) {
            IsothermSampleKind.MB_HYDROGEL_LANGMUIR -> IsothermExperiment(
                id = id,
                title = "Chitosan Hydrogel · Methylene Blue",
                notes = "Batch equilibrium study (V = 50 mL, m = 25 mg, pH 7.0)",
                inputMode = IsothermInputMode.BATCH.name,
                volumeText = "50",
                volumeUnit = IsothermVolumeUnit.ML.name,
                massText = "25",
                massUnit = IsothermMassUnit.MG.name,
                concUnit = IsothermConcUnit.MG_L.name,
                capacityUnit = IsothermCapacityUnit.MG_G.name,
                tempText = "25",
                tempUnit = IsothermTempUnit.CELSIUS.name,
                molarMassText = "319.85",
                adsorbatePresetId = "mb",
                rows = listOf(
                    IsothermDataRow(c0Text = "20", ceText = "1.6"),
                    IsothermDataRow(c0Text = "40", ceText = "4.5"),
                    IsothermDataRow(c0Text = "60", ceText = "9.2"),
                    IsothermDataRow(c0Text = "80", ceText = "16.4"),
                    IsothermDataRow(c0Text = "100", ceText = "26.8"),
                    IsothermDataRow(c0Text = "140", ceText = "53.2"),
                    IsothermDataRow(c0Text = "180", ceText = "86.5"),
                    IsothermDataRow(c0Text = "220", ceText = "122.4")
                ),
                updatedAtMillis = now
            )

            IsothermSampleKind.PB_ACTIVATED_CARBON_FREUNDLICH -> IsothermExperiment(
                id = id,
                title = "Activated Carbon · Pb²⁺",
                notes = "Heterogeneous Freundlich / Sips uptake at pH 5.5",
                inputMode = IsothermInputMode.DIRECT.name,
                volumeText = "50",
                volumeUnit = IsothermVolumeUnit.ML.name,
                massText = "25",
                massUnit = IsothermMassUnit.MG.name,
                concUnit = IsothermConcUnit.MG_L.name,
                capacityUnit = IsothermCapacityUnit.MG_G.name,
                tempText = "25",
                tempUnit = IsothermTempUnit.CELSIUS.name,
                molarMassText = "207.2",
                adsorbatePresetId = "pb",
                rows = listOf(
                    IsothermDataRow(ceText = "2.5", qeText = "24.8"),
                    IsothermDataRow(ceText = "6.0", qeText = "38.2"),
                    IsothermDataRow(ceText = "12.5", qeText = "54.1"),
                    IsothermDataRow(ceText = "25.0", qeText = "74.6"),
                    IsothermDataRow(ceText = "45.0", qeText = "96.4"),
                    IsothermDataRow(ceText = "75.0", qeText = "119.0"),
                    IsothermDataRow(ceText = "110.0", qeText = "138.2"),
                    IsothermDataRow(ceText = "160.0", qeText = "157.5")
                ),
                updatedAtMillis = now
            )

            IsothermSampleKind.CONGO_RED_MOF_DR -> IsothermExperiment(
                id = id,
                title = "UiO-66 MOF · Congo Red",
                notes = "Chemisorption equilibrium at 35 °C (V = 40 mL, m = 20 mg)",
                inputMode = IsothermInputMode.BATCH.name,
                volumeText = "40",
                volumeUnit = IsothermVolumeUnit.ML.name,
                massText = "20",
                massUnit = IsothermMassUnit.MG.name,
                concUnit = IsothermConcUnit.MG_L.name,
                capacityUnit = IsothermCapacityUnit.MG_G.name,
                tempText = "35",
                tempUnit = IsothermTempUnit.CELSIUS.name,
                molarMassText = "696.66",
                adsorbatePresetId = "cr_dye",
                rows = listOf(
                    IsothermDataRow(c0Text = "25", ceText = "1.2"),
                    IsothermDataRow(c0Text = "50", ceText = "3.4"),
                    IsothermDataRow(c0Text = "80", ceText = "7.8"),
                    IsothermDataRow(c0Text = "120", ceText = "17.5"),
                    IsothermDataRow(c0Text = "160", ceText = "33.0"),
                    IsothermDataRow(c0Text = "210", ceText = "61.2"),
                    IsothermDataRow(c0Text = "260", ceText = "98.0"),
                    IsothermDataRow(c0Text = "320", ceText = "147.8")
                ),
                updatedAtMillis = now
            )
        }
    }
}
