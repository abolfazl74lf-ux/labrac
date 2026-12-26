package com.example.ui.calculators.enzyme

import java.util.Locale
import java.util.UUID

enum class EnzymeTab(val title: String) {
    MM_HILL_FIT("MM & Hill Fit"),
    INHIBITION_LAB("Inhibition Lab"),
    IC50_KI("IC50 ⇌ Ki")
}

enum class EnzymeChartView(val label: String) {
    V_VS_S("v₀ vs [S]"),
    LINEWEAVER_BURK("Lineweaver–Burk"),
    RESIDUALS("Residuals")
}

enum class SubstrateUnit(val label: String, val toMolarFactor: Double) {
    NM("nM", 1e-9),
    UM("µM", 1e-6),
    MM("mM", 1e-3);

    fun toMolar(value: Double): Double = value * toMolarFactor
}

enum class VelocityUnit(
    val label: String,
    val concToMolarFactor: Double?,
    val timeToSecondsFactor: Double
) {
    NM_S("nM/s", 1e-9, 1.0),
    UM_S("µM/s", 1e-6, 1.0),
    UM_MIN("µM/min", 1e-6, 60.0),
    MM_MIN("mM/min", 1e-3, 60.0),
    AU_MIN("AU/min", null, 60.0);

    val isMolar: Boolean get() = concToMolarFactor != null

    fun toMolarPerSecond(value: Double): Double? {
        val factor = concToMolarFactor ?: return null
        return (value * factor) / timeToSecondsFactor
    }
}

enum class EnzymeConcUnit(val label: String, val toMolarFactor: Double) {
    NM("nM", 1e-9),
    UM("µM", 1e-6),
    MM("mM", 1e-3);

    fun toMolar(value: Double): Double = value * toMolarFactor
}

data class EnzymeDataRow(
    val id: String = UUID.randomUUID().toString(),
    val sText: String = "",
    val vText: String = ""
)

data class EnzymeAssay(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val substrateName: String = "",
    val inhibitorName: String = "",
    val notes: String = "",
    val substrateUnit: String = SubstrateUnit.UM.name,
    val velocityUnit: String = VelocityUnit.UM_S.name,
    val enzymeConcText: String = "0.05",
    val enzymeConcUnit: String = EnzymeConcUnit.UM.name,
    val rows: List<EnzymeDataRow> = emptyList(),
    val bestModelSummary: String? = null,
    val updatedAtMillis: Long = System.currentTimeMillis(),
    // Step 2 nullable fields for safe Gson migration of Step 1 saved assays
    val inhibitorConcText: String? = null,
    val inhibitorConcUnit: String? = null,
    val inhibitedRows: List<EnzymeDataRow>? = null
) {
    fun substrateUnitEnum(): SubstrateUnit =
        SubstrateUnit.entries.firstOrNull { it.name == substrateUnit } ?: SubstrateUnit.UM

    fun velocityUnitEnum(): VelocityUnit =
        VelocityUnit.entries.firstOrNull { it.name == velocityUnit } ?: VelocityUnit.UM_S

    fun enzymeConcUnitEnum(): EnzymeConcUnit =
        EnzymeConcUnit.entries.firstOrNull { it.name == enzymeConcUnit } ?: EnzymeConcUnit.UM

    fun inhibitorConcUnitEnum(): SubstrateUnit =
        SubstrateUnit.entries.firstOrNull { it.name == inhibitorConcUnit } ?: substrateUnitEnum()

    fun safeInhibitedRows(): List<EnzymeDataRow> = inhibitedRows.orEmpty()
}

data class ValidEnzymePoint(
    val rowId: String,
    val s: Double,
    val v: Double
)

data class TurnoverMetrics(
    val kCatPerSec: Double,
    val kCatOverKmPerMs: Double,
    val isDiffusionLimited: Boolean
)

object EnzymeMath {

    fun parseDouble(raw: String): Double? {
        val cleaned = raw.trim().replace(',', '.')
        if (cleaned.isEmpty()) return null
        return cleaned.toDoubleOrNull()?.takeIf { it.isFinite() }
    }

    fun formatCompact(value: Double, decimals: Int = 3): String {
        if (!value.isFinite()) return "—"
        val s = String.format(Locale.US, "%.${decimals}f", value)
        return if (s.contains('.')) s.trimEnd('0').trimEnd('.') else s
    }

    fun computeValidPoints(assay: EnzymeAssay): List<ValidEnzymePoint> =
        assay.rows.mapNotNull { row ->
            val s = parseDouble(row.sText)?.takeIf { it > 0.0 } ?: return@mapNotNull null
            val v = parseDouble(row.vText)?.takeIf { it >= 0.0 } ?: return@mapNotNull null
            ValidEnzymePoint(row.id, s, v)
        }.sortedBy { it.s }

    fun validPointCount(assay: EnzymeAssay): Int =
        computeValidPoints(assay).size

    /**
     * Computes exact catalytic turnover kcat (s^-1) and catalytic efficiency kcat/Km (M^-1 s^-1)
     * whenever [E]t > 0 and v0 uses a molar concentration unit (not AU/min).
     */
    fun computeTurnover(
        vMax: Double,
        kmOrK05: Double,
        substrateUnit: SubstrateUnit,
        velocityUnit: VelocityUnit,
        enzymeConc: Double?,
        enzymeConcUnit: EnzymeConcUnit
    ): TurnoverMetrics? {
        if (!velocityUnit.isMolar) return null
        val et = enzymeConc?.takeIf { it > 0.0 && it.isFinite() } ?: return null
        if (!vMax.isFinite() || vMax <= 0.0 || !kmOrK05.isFinite() || kmOrK05 <= 0.0) return null
        val vMaxMs = velocityUnit.toMolarPerSecond(vMax) ?: return null
        val etM = enzymeConcUnit.toMolar(et)
        val kmM = substrateUnit.toMolar(kmOrK05)
        if (etM <= 0.0 || kmM <= 0.0) return null
        val kCat = vMaxMs / etM
        val efficiency = kCat / kmM
        if (!kCat.isFinite() || !efficiency.isFinite()) return null
        return TurnoverMetrics(
            kCatPerSec = kCat,
            kCatOverKmPerMs = efficiency,
            isDiffusionLimited = efficiency >= 1e8 * (1.0 - 1e-9)
        )
    }

    fun parseCsvRows(raw: String): List<EnzymeDataRow> {
        val out = mutableListOf<EnzymeDataRow>()
        raw.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) return@forEach
            val tokens = trimmed.split(Regex("[,;\\t\\s]+")).filter { it.isNotBlank() }
            if (tokens.size < 2) return@forEach
            val sVal = tokens[0].replace(',', '.').toDoubleOrNull() ?: return@forEach
            val vVal = tokens[1].replace(',', '.').toDoubleOrNull() ?: return@forEach
            if (!sVal.isFinite() || !vVal.isFinite()) return@forEach
            out.add(EnzymeDataRow(sText = formatCompact(sVal, 5), vText = formatCompact(vVal, 5)))
        }
        return out
    }
}

enum class EnzymeSampleKind(val title: String, val subtitle: String) {
    HRP_TMB_MM(
        "Classic Michaelis–Menten",
        "Peroxidase / TMB · µM, µM/s"
    ),
    ALLOSTERIC_HILL(
        "Allosteric Positive Cooperativity",
        "Hill nH ≈ 2.6 · µM, µM/min"
    ),
    ACHE_SUBSTRATE_INHIBITION(
        "Substrate Inhibition (Haldane)",
        "Acetylcholinesterase / High [S] · mM, µM/s"
    )
}

object EnzymeSampleDatasets {

    fun createSample(kind: EnzymeSampleKind, existingId: String? = null): EnzymeAssay {
        val id = existingId ?: UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        return when (kind) {
            EnzymeSampleKind.HRP_TMB_MM -> EnzymeAssay(
                id = id,
                title = "HRP / TMB Nanozyme Assay",
                substrateName = "TMB",
                notes = "Peroxidase-like colorimetric assay in acetate buffer (pH 4.0, 25 °C)",
                substrateUnit = SubstrateUnit.UM.name,
                velocityUnit = VelocityUnit.UM_S.name,
                enzymeConcText = "0.02",
                enzymeConcUnit = EnzymeConcUnit.UM.name,
                rows = listOf(
                    EnzymeDataRow(sText = "10", vText = "0.35"),
                    EnzymeDataRow(sText = "20", vText = "0.59"),
                    EnzymeDataRow(sText = "40", vText = "0.90"),
                    EnzymeDataRow(sText = "75", vText = "1.18"),
                    EnzymeDataRow(sText = "120", vText = "1.37"),
                    EnzymeDataRow(sText = "200", vText = "1.52"),
                    EnzymeDataRow(sText = "350", vText = "1.65"),
                    EnzymeDataRow(sText = "500", vText = "1.71")
                ),
                updatedAtMillis = now
            )

            EnzymeSampleKind.ALLOSTERIC_HILL -> EnzymeAssay(
                id = id,
                title = "PFK-1 Allosteric Cooperativity",
                substrateName = "Fructose-6-P",
                notes = "Positive cooperativity sigmoidal curve (Hill nH ≈ 2.6)",
                substrateUnit = SubstrateUnit.UM.name,
                velocityUnit = VelocityUnit.UM_MIN.name,
                enzymeConcText = "0.1",
                enzymeConcUnit = EnzymeConcUnit.UM.name,
                rows = listOf(
                    EnzymeDataRow(sText = "10", vText = "0.32"),
                    EnzymeDataRow(sText = "20", vText = "1.95"),
                    EnzymeDataRow(sText = "30", vText = "5.30"),
                    EnzymeDataRow(sText = "40", vText = "9.85"),
                    EnzymeDataRow(sText = "50", vText = "14.4"),
                    EnzymeDataRow(sText = "65", vText = "19.8"),
                    EnzymeDataRow(sText = "90", vText = "24.8"),
                    EnzymeDataRow(sText = "140", vText = "28.3"),
                    EnzymeDataRow(sText = "220", vText = "29.5")
                ),
                updatedAtMillis = now
            )

            EnzymeSampleKind.ACHE_SUBSTRATE_INHIBITION -> EnzymeAssay(
                id = id,
                title = "Acetylcholinesterase (High [S])",
                substrateName = "Acetylthiocholine",
                notes = "Classic Haldane substrate inhibition at elevated [S]",
                substrateUnit = SubstrateUnit.MM.name,
                velocityUnit = VelocityUnit.UM_S.name,
                enzymeConcText = "0.05",
                enzymeConcUnit = EnzymeConcUnit.NM.name,
                rows = listOf(
                    EnzymeDataRow(sText = "0.05", vText = "0.95"),
                    EnzymeDataRow(sText = "0.15", vText = "2.15"),
                    EnzymeDataRow(sText = "0.30", vText = "3.05"),
                    EnzymeDataRow(sText = "0.60", vText = "3.60"),
                    EnzymeDataRow(sText = "1.20", vText = "3.58"),
                    EnzymeDataRow(sText = "2.50", vText = "2.95"),
                    EnzymeDataRow(sText = "5.00", vText = "2.02"),
                    EnzymeDataRow(sText = "10.0", vText = "1.20")
                ),
                updatedAtMillis = now
            )
        }
    }
}
