package com.example.ui.calculators.physical.kinetics

import java.util.Locale
import java.util.UUID

/**
 * Physical direction / normalization mode of a kinetic time-series dataset.
 */
enum class KineticDataMode(
    val chipLabel: String,
    val badgeLabel: String,
    val yColumnHeader: String,
    val defaultYUnit: KineticYUnit
) {
    DECAY(
        chipLabel = "Decay C(t) / Abs",
        badgeLabel = "Decay C(t)",
        yColumnHeader = "C(t) / Abs",
        defaultYUnit = KineticYUnit.AU
    ),
    UPTAKE(
        chipLabel = "Uptake q(t)",
        badgeLabel = "Uptake q(t)",
        yColumnHeader = "q(t)",
        defaultYUnit = KineticYUnit.MG_PER_G
    ),
    FRACTION(
        chipLabel = "Fraction α(t)",
        badgeLabel = "Fraction α(t)",
        yColumnHeader = "α(t)",
        defaultYUnit = KineticYUnit.FRACTION
    )
}

enum class KineticTimeUnit(val label: String) {
    SECONDS("s"),
    MINUTES("min"),
    HOURS("h"),
    DAYS("day")
}

enum class KineticYUnit(val label: String) {
    MOLAR("M"),
    MILLIMOLAR("mM"),
    MG_PER_L("mg/L"),
    AU("AU"),
    MG_PER_G("mg/g"),
    PERCENT("%"),
    FRACTION("Fraction")
}

enum class KineticTempUnit(val label: String) {
    CELSIUS("°C"),
    KELVIN("K")
}

/**
 * Editable (t, Y) measurement pair stored as strings for smooth numeric editing without cursor jumps.
 */
data class KineticDataPoint(
    val id: String = UUID.randomUUID().toString(),
    val timeText: String = "",
    val valueText: String = ""
) {
    val timeValue: Double? get() = timeText.trim().replace(',', '.').toDoubleOrNull()
    val yValue: Double? get() = valueText.trim().replace(',', '.').toDoubleOrNull()
    val isValidNumeric: Boolean get() {
        val t = timeValue
        val y = yValue
        return t != null && y != null && t.isFinite() && y.isFinite()
    }
}

/**
 * Saved kinetic experiment profile with raw dataset, units, optional temperature,
 * and cached winning-model summary populated once fitted.
 */
data class KineticExperiment(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "Untitled Kinetic Run",
    val mode: KineticDataMode = KineticDataMode.DECAY,
    val timeUnit: KineticTimeUnit = KineticTimeUnit.MINUTES,
    val yUnit: KineticYUnit = KineticYUnit.AU,
    val tempText: String = "",
    val tempUnit: KineticTempUnit = KineticTempUnit.CELSIUS,
    val points: List<KineticDataPoint> = emptyList(),
    val bestModelName: String? = null,
    val bestModelR2: Double? = null,
    val bestHalfLife: Double? = null,
    val autoSortByTime: Boolean = true,
    val updatedAt: Long = System.currentTimeMillis()
) {
    val validPointCount: Int
        get() = points.count { it.isValidNumeric }

    val formattedTemperaturePill: String?
        get() {
            val cleaned = tempText.trim()
            if (cleaned.isEmpty()) return null
            val num = cleaned.replace(',', '.').toDoubleOrNull() ?: return null
            val formatted = if (num % 1.0 == 0.0) {
                num.toInt().toString()
            } else {
                String.format(Locale.US, "%.1f", num)
            }
            return "$formatted ${tempUnit.label}"
        }

    val formattedBestModelPill: String?
        get() {
            val model = bestModelName?.takeIf { it.isNotBlank() } ?: return null
            val r2 = bestModelR2
            return if (r2 != null && r2.isFinite()) {
                "Best: $model · R² ${String.format(Locale.US, "%.3f", r2)}"
            } else {
                "Best: $model"
            }
        }

    val formattedBestHalfLifePill: String?
        get() {
            val h = bestHalfLife ?: return null
            if (!h.isFinite() || h < 0.0) return null
            return "t½ ${formatKineticValue(h)} ${timeUnit.label}"
        }

    /**
     * Stable signature of all fit-affecting inputs so Tab 2 auto-fits only when data changes.
     */
    fun dataSignature(): String = buildString {
        append(id).append('|')
        append(mode.name).append('|')
        append(timeUnit.name).append('|')
        append(yUnit.name).append('|')
        points.forEach { pt ->
            val t = pt.timeValue
            val y = pt.yValue
            if (t != null && y != null && t.isFinite() && y.isFinite()) {
                append(t).append(',').append(y).append(';')
            }
        }
    }
}

enum class AkaikeEvidence(val label: String) {
    BEST("Best"),
    STRONG("Strong"),
    MODERATE("Moderate"),
    WEAK("Weak")
}

fun classifyAkaikeEvidence(deltaAicc: Double): AkaikeEvidence = when {
    deltaAicc <= 1e-6 -> AkaikeEvidence.BEST
    deltaAicc <= 2.0 -> AkaikeEvidence.STRONG
    deltaAicc <= 7.0 -> AkaikeEvidence.MODERATE
    else -> AkaikeEvidence.WEAK
}

fun formatKineticValue(value: Double): String {
    if (!value.isFinite()) return "—"
    val absVal = kotlin.math.abs(value)
    return when {
        absVal == 0.0 -> "0"
        absVal >= 10_000.0 || absVal < 0.001 -> String.format(Locale.US, "%.2e", value)
        absVal >= 100.0 -> String.format(Locale.US, "%.1f", value)
        absVal >= 10.0 -> String.format(Locale.US, "%.2f", value)
        absVal >= 1.0 -> String.format(Locale.US, "%.3f", value)
        else -> String.format(Locale.US, "%.4f", value)
    }
}

data class KineticSampleDataset(
    val id: String,
    val menuLabel: String,
    val experimentName: String,
    val mode: KineticDataMode,
    val timeUnit: KineticTimeUnit,
    val yUnit: KineticYUnit,
    val tempText: String,
    val tempUnit: KineticTempUnit,
    val pairs: List<Pair<String, String>>
) {
    fun toDataPoints(): List<KineticDataPoint> =
        pairs.map { (t, y) -> KineticDataPoint(timeText = t, valueText = y) }
}

object KineticSamples {
    val photocatalyticDecay = KineticSampleDataset(
        id = "photocatalytic_decay",
        menuLabel = "Photocatalytic Decay (1st-Order · Abs vs min)",
        experimentName = "Methylene Blue Photocatalytic Decay",
        mode = KineticDataMode.DECAY,
        timeUnit = KineticTimeUnit.MINUTES,
        yUnit = KineticYUnit.AU,
        tempText = "25",
        tempUnit = KineticTempUnit.CELSIUS,
        pairs = listOf(
            "0" to "1.200",
            "5" to "0.985",
            "10" to "0.802",
            "15" to "0.658",
            "20" to "0.538",
            "30" to "0.362",
            "45" to "0.198",
            "60" to "0.109",
            "75" to "0.062",
            "90" to "0.036"
        )
    )

    val hydrogelDyeAdsorption = KineticSampleDataset(
        id = "hydrogel_dye_adsorption",
        menuLabel = "Hydrogel Dye Adsorption (PSO · q(t) mg/g vs min)",
        experimentName = "Hydrogel Dye Adsorption (PSO)",
        mode = KineticDataMode.UPTAKE,
        timeUnit = KineticTimeUnit.MINUTES,
        yUnit = KineticYUnit.MG_PER_G,
        tempText = "25",
        tempUnit = KineticTempUnit.CELSIUS,
        pairs = listOf(
            "0" to "0.0",
            "5" to "18.4",
            "10" to "28.9",
            "15" to "35.6",
            "20" to "40.2",
            "30" to "46.1",
            "45" to "51.0",
            "60" to "53.8",
            "90" to "56.9",
            "120" to "58.4"
        )
    )

    val hydrogelDrugRelease = KineticSampleDataset(
        id = "hydrogel_drug_release",
        menuLabel = "Hydrogel Drug Release (Korsmeyer–Peppas · % vs h)",
        experimentName = "Hydrogel Drug Release Profile",
        mode = KineticDataMode.FRACTION,
        timeUnit = KineticTimeUnit.HOURS,
        yUnit = KineticYUnit.PERCENT,
        tempText = "37",
        tempUnit = KineticTempUnit.CELSIUS,
        pairs = listOf(
            "0" to "0.0",
            "0.5" to "14.2",
            "1" to "22.1",
            "2" to "34.0",
            "3" to "43.5",
            "4" to "51.8",
            "6" to "65.2",
            "8" to "75.6",
            "12" to "89.4",
            "16" to "96.2"
        )
    )

    val autocatalyticSigmoidal = KineticSampleDataset(
        id = "autocatalytic_sigmoidal",
        menuLabel = "Autocatalytic Sigmoidal Reaction (α vs min)",
        experimentName = "Autocatalytic Sigmoidal Reaction",
        mode = KineticDataMode.FRACTION,
        timeUnit = KineticTimeUnit.MINUTES,
        yUnit = KineticYUnit.FRACTION,
        tempText = "40",
        tempUnit = KineticTempUnit.CELSIUS,
        pairs = listOf(
            "0" to "0.00",
            "5" to "0.02",
            "10" to "0.05",
            "15" to "0.11",
            "20" to "0.23",
            "25" to "0.41",
            "30" to "0.62",
            "35" to "0.79",
            "40" to "0.90",
            "50" to "0.98"
        )
    )

    val all: List<KineticSampleDataset> = listOf(
        photocatalyticDecay,
        hydrogelDyeAdsorption,
        hydrogelDrugRelease,
        autocatalyticSigmoidal
    )

    fun defaultStarterExperiments(): List<KineticExperiment> {
        val now = System.currentTimeMillis()
        return listOf(
            KineticExperiment(
                id = "starter_photocatalytic_decay",
                name = photocatalyticDecay.experimentName,
                mode = photocatalyticDecay.mode,
                timeUnit = photocatalyticDecay.timeUnit,
                yUnit = photocatalyticDecay.yUnit,
                tempText = photocatalyticDecay.tempText,
                tempUnit = photocatalyticDecay.tempUnit,
                points = photocatalyticDecay.toDataPoints(),
                bestModelName = null,
                bestModelR2 = null,
                autoSortByTime = true,
                updatedAt = now
            ),
            KineticExperiment(
                id = "starter_hydrogel_adsorption",
                name = hydrogelDyeAdsorption.experimentName,
                mode = hydrogelDyeAdsorption.mode,
                timeUnit = hydrogelDyeAdsorption.timeUnit,
                yUnit = hydrogelDyeAdsorption.yUnit,
                tempText = hydrogelDyeAdsorption.tempText,
                tempUnit = hydrogelDyeAdsorption.tempUnit,
                points = hydrogelDyeAdsorption.toDataPoints(),
                bestModelName = null,
                bestModelR2 = null,
                autoSortByTime = true,
                updatedAt = now - 60_000L
            )
        )
    }
}

data class CsvParseResult(
    val points: List<KineticDataPoint>,
    val skippedLines: Int
)

/**
 * Parses pasted tabular kinetic data separated by commas, semicolons, tabs, or whitespace.
 * Automatically skips blank lines, comments (#), and non-numeric header rows.
 */
fun parseCsvKineticPoints(rawText: String): CsvParseResult {
    val parsed = mutableListOf<KineticDataPoint>()
    var skipped = 0

    rawText.lineSequence().forEach { line ->
        val trimmed = line.trim()
        if (trimmed.isEmpty() || trimmed.startsWith("#")) return@forEach

        val delimiterTokens = when {
            trimmed.contains('\t') -> trimmed.split('\t')
            trimmed.contains(';') -> trimmed.split(';')
            trimmed.contains(',') -> trimmed.split(',')
            else -> trimmed.split(Regex("\\s+"))
        }.map { it.trim().trim('"', '\'') }.filter { it.isNotEmpty() }

        if (delimiterTokens.size < 2) {
            skipped++
            return@forEach
        }

        val tNum = delimiterTokens[0].toDoubleOrNull()
        val yNum = delimiterTokens[1].toDoubleOrNull()
        if (tNum == null || yNum == null || !tNum.isFinite() || !yNum.isFinite()) {
            skipped++
            return@forEach
        }

        parsed += KineticDataPoint(
            timeText = delimiterTokens[0],
            valueText = delimiterTokens[1]
        )
    }

    return CsvParseResult(points = parsed, skippedLines = skipped)
}

/**
 * Returns a copy of [points] sorted ascending by numeric time. Rows with blank/non-numeric
 * time stay at the end in their original relative order so users can continue typing smoothly.
 */
fun sortKineticPointsByTime(points: List<KineticDataPoint>): List<KineticDataPoint> {
    return points.withIndex()
        .sortedWith(
            compareBy<IndexedValue<KineticDataPoint>>(
                { it.value.timeValue == null },
                { it.value.timeValue ?: Double.POSITIVE_INFINITY },
                { it.index }
            )
        )
        .map { it.value }
}

/**
 * Filters saved kinetic experiments by name, data mode label, units, or fitted winning model name.
 */
fun filterKineticExperiments(
    experiments: List<KineticExperiment>,
    query: String
): List<KineticExperiment> {
    val trimmed = query.trim()
    if (trimmed.isEmpty()) return experiments
    val q = trimmed.lowercase(Locale.US)
    return experiments.filter { exp ->
        exp.name.lowercase(Locale.US).contains(q) ||
            exp.mode.chipLabel.lowercase(Locale.US).contains(q) ||
            exp.mode.badgeLabel.lowercase(Locale.US).contains(q) ||
            (exp.bestModelName?.lowercase(Locale.US)?.contains(q) == true) ||
            exp.timeUnit.label.lowercase(Locale.US).contains(q) ||
            exp.yUnit.label.lowercase(Locale.US).contains(q) ||
            (exp.formattedTemperaturePill?.lowercase(Locale.US)?.contains(q) == true)
    }
}
