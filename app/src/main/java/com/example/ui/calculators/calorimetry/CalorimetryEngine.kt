package com.example.ui.calculators.calorimetry

import java.util.Locale
import kotlin.math.abs

data class CoffeeCupResult(
    val massG: Double,
    val cpJPerGC: Double,
    val cCalJPerC: Double,
    val deltaTC: Double,
    val qCalJ: Double,
    val qRxnJ: Double,
    val moles: Double,
    val deltaHKjPerMol: Double,
    val deltaHKcalPerMol: Double,
    val isExothermic: Boolean,
    val stepLines: List<String>
)

data class BombResult(
    val cBombJPerC: Double,
    val deltaTC: Double,
    val qWireJ: Double,
    val qCalJ: Double,
    val qVJ: Double,
    val moles: Double,
    val sampleMassG: Double?,
    val deltaUKjPerMol: Double,
    val deltaHCorrectionKjPerMol: Double,
    val deltaHKjPerMol: Double,
    val deltaHKcalPerMol: Double,
    val specificEnergyKjPerG: Double?,
    val isExothermic: Boolean,
    val stepLines: List<String>
)

data class BenzoicCalibrationResult(
    val massG: Double,
    val qSampleJ: Double,
    val qWireJ: Double,
    val deltaTC: Double,
    val cBombJPerC: Double,
    val cBombKjPerC: Double,
    val stepLines: List<String>
)

data class WaterMixCalibrationResult(
    val mColdG: Double,
    val tColdC: Double,
    val mHotG: Double,
    val tHotC: Double,
    val tFinalC: Double,
    val cCalJPerC: Double,
    val isNegativeWarning: Boolean,
    val stepLines: List<String>
)

data class ThermogramPoint(
    val time: Double,
    val temp: Double,
    val isPre: Boolean,
    val skipped: Boolean
)

data class OlsLine(
    val slope: Double,
    val intercept: Double,
    val r2: Double
) {
    fun eval(t: Double): Double = slope * t + intercept
}

data class CoolingCurveResult(
    val mixingTimeT0: Double,
    val preLine: OlsLine,
    val postLine: OlsLine,
    val tPreAtT0: Double,
    val tPostAtT0: Double,
    val deltaTCorr: Double,
    val allPoints: List<ThermogramPoint>,
    val preCount: Int,
    val postCount: Int
)

object CalorimetryEngine {

    const val GAS_CONSTANT_R = 8.314462618 // J/(mol·K)
    const val KJ_PER_KCAL = 4.184
    const val NIST_BENZOIC_ACID_DH_KJ_PER_G = -26.434 // kJ/g (NIST standard reference value)
    const val WATER_CP_J_PER_G_C = 4.184

    fun parseDouble(raw: String): Double? {
        val cleaned = raw.trim().replace(',', '.')
        if (cleaned.isEmpty()) return null
        return cleaned.toDoubleOrNull()?.takeIf { it.isFinite() }
    }

    fun formatNum(value: Double, decimals: Int = 2): String {
        if (!value.isFinite()) return "—"
        val s = String.format(Locale.US, "%.${decimals}f", value)
        return if (s.contains('.')) s.trimEnd('0').trimEnd('.') else s
    }

    fun formatSigned(value: Double, decimals: Int = 2): String {
        if (!value.isFinite()) return "—"
        val absStr = formatNum(abs(value), decimals)
        return if (value >= 0.0) "+$absStr" else "−$absStr"
    }

    fun computeCoffeeCup(session: CalorimetrySession): Pair<CoffeeCupResult?, String?> {
        val massG = if (session.ccUseVolumeDensity) {
            val vol = parseDouble(session.ccVolumeMlText) ?: return null to "Enter solution volume (mL)."
            val dens = parseDouble(session.ccDensityText) ?: return null to "Enter solution density (g/mL)."
            if (vol <= 0.0 || dens <= 0.0) return null to "Volume and density must be positive."
            vol * dens
        } else {
            val m = parseDouble(session.ccMassText) ?: return null to "Enter solution mass (g)."
            if (m <= 0.0) return null to "Solution mass must be positive."
            m
        }

        val cp = parseDouble(session.ccCpText) ?: return null to "Enter specific heat capacity cp."
        if (cp <= 0.0) return null to "Specific heat capacity cp must be positive."
        val cCal = (parseDouble(session.ccCalConstText) ?: 0.0).coerceAtLeast(0.0)
        val ti = parseDouble(session.ccTempInitText) ?: return null to "Enter initial temperature Ti."
        val tf = parseDouble(session.ccTempFinalText) ?: return null to "Enter final temperature Tf."
        val molesRaw = parseDouble(session.ccMolesText) ?: return null to "Enter moles of limiting reagent n."
        if (molesRaw <= 0.0) return null to "Moles of limiting reagent must be positive."

        val moles = molesRaw * session.ccMolesUnitEnum().toMolFactor
        val deltaT = tf - ti
        val totalCap = massG * cp + cCal
        val qCalJ = totalCap * deltaT
        val qRxnJ = -qCalJ
        val deltaHKj = (qRxnJ / 1000.0) / moles
        val deltaHKcal = deltaHKj / KJ_PER_KCAL
        val tLabel = session.ccTempUnitEnum().label

        val steps = buildList {
            if (session.ccUseVolumeDensity) {
                add("m = V × ρ = ${formatNum(parseDouble(session.ccVolumeMlText) ?: 0.0, 2)} mL × ${formatNum(parseDouble(session.ccDensityText) ?: 0.0, 3)} g/mL = ${formatNum(massG, 2)} g")
            }
            add("ΔT = Tf − Ti = ${formatNum(tf, 3)} − ${formatNum(ti, 3)} = ${formatSigned(deltaT, 3)} $tLabel")
            add("q_cal = (m·cp + C_cal)·ΔT = (${formatNum(massG, 2)} × ${formatNum(cp, 3)} + ${formatNum(cCal, 2)}) × ${formatNum(deltaT, 3)} = ${formatSigned(qCalJ, 1)} J")
            add("q_rxn = −q_cal = ${formatSigned(qRxnJ, 1)} J (${formatSigned(qRxnJ / 1000.0, 3)} kJ)")
            add("ΔH_rxn = q_rxn / n = ${formatSigned(qRxnJ / 1000.0, 3)} kJ / ${formatNum(moles, 5)} mol = ${formatSigned(deltaHKj, 2)} kJ/mol (${formatSigned(deltaHKcal, 2)} kcal/mol)")
        }

        return CoffeeCupResult(
            massG = massG,
            cpJPerGC = cp,
            cCalJPerC = cCal,
            deltaTC = deltaT,
            qCalJ = qCalJ,
            qRxnJ = qRxnJ,
            moles = moles,
            deltaHKjPerMol = deltaHKj,
            deltaHKcalPerMol = deltaHKcal,
            isExothermic = deltaHKj <= 0.0,
            stepLines = steps
        ) to null
    }

    fun computeBomb(session: CalorimetrySession): Pair<BombResult?, String?> {
        val cBombRaw = parseDouble(session.bombHeatCapText) ?: return null to "Enter calorimeter heat capacity C_bomb."
        if (cBombRaw <= 0.0) return null to "C_bomb must be positive."
        val cBombJPerC = cBombRaw * session.bombHeatCapUnitEnum().toJPerCFactor

        val deltaT = parseDouble(session.bombDeltaTText) ?: return null to "Enter temperature rise ΔT (°C)."
        if (deltaT == 0.0) return null to "ΔT must be non-zero."

        val qWireJ = (parseDouble(session.bombWireHeatText) ?: 0.0).coerceAtLeast(0.0)
        val deltaNGas = parseDouble(session.bombDeltaNGasText) ?: 0.0
        val refTempK = (parseDouble(session.bombRefTempKText) ?: 298.15).takeIf { it > 0.0 }
            ?: return null to "Reference temperature T must be > 0 K."

        val moles: Double
        val sampleMassG: Double?
        if (session.bombInputModeEnum() == BombInputMode.MASS_AND_MM) {
            val m = parseDouble(session.bombMassText) ?: return null to "Enter sample mass (g)."
            val mm = parseDouble(session.bombMolarMassText) ?: return null to "Enter molar mass (g/mol)."
            if (m <= 0.0 || mm <= 0.0) return null to "Sample mass and molar mass must be positive."
            sampleMassG = m
            moles = m / mm
        } else {
            val nRaw = parseDouble(session.bombDirectMolesText) ?: return null to "Enter moles of sample n."
            if (nRaw <= 0.0) return null to "Moles n must be positive."
            moles = nRaw * session.bombDirectMolesUnitEnum().toMolFactor
            sampleMassG = null
        }

        val qCalJ = cBombJPerC * deltaT
        val qVJ = -(qCalJ - qWireJ)
        val deltaUKj = (qVJ / 1000.0) / moles
        val correctionKj = (deltaNGas * GAS_CONSTANT_R * refTempK) / 1000.0
        val deltaHKj = deltaUKj + correctionKj
        val deltaHKcal = deltaHKj / KJ_PER_KCAL
        val specificEnergyKjPerG = sampleMassG?.let { (qVJ / 1000.0) / it }

        val steps = buildList {
            add("C_bomb = ${formatNum(cBombJPerC, 1)} J/°C (${formatNum(cBombJPerC / 1000.0, 3)} kJ/°C)")
            add("q_v = −(C_bomb·ΔT − q_wire) = −(${formatNum(qCalJ, 1)} − ${formatNum(qWireJ, 1)}) = ${formatSigned(qVJ, 1)} J")
            add("n = ${formatNum(moles, 6)} mol")
            add("ΔU_rxn = q_v / n = ${formatSigned(qVJ / 1000.0, 3)} kJ / ${formatNum(moles, 6)} mol = ${formatSigned(deltaUKj, 2)} kJ/mol")
            add("Δn_gas·R·T = ${formatNum(deltaNGas, 2)} × 8.3145 × ${formatNum(refTempK, 2)} / 1000 = ${formatSigned(correctionKj, 2)} kJ/mol")
            add("ΔH_rxn = ΔU_rxn + Δn_gas·R·T = ${formatSigned(deltaHKj, 2)} kJ/mol (${formatSigned(deltaHKcal, 2)} kcal/mol)")
            specificEnergyKjPerG?.let {
                add("Specific energy = q_v / m = ${formatSigned(it, 2)} kJ/g (${formatSigned(it, 2)} MJ/kg)")
            }
        }

        return BombResult(
            cBombJPerC = cBombJPerC,
            deltaTC = deltaT,
            qWireJ = qWireJ,
            qCalJ = qCalJ,
            qVJ = qVJ,
            moles = moles,
            sampleMassG = sampleMassG,
            deltaUKjPerMol = deltaUKj,
            deltaHCorrectionKjPerMol = correctionKj,
            deltaHKjPerMol = deltaHKj,
            deltaHKcalPerMol = deltaHKcal,
            specificEnergyKjPerG = specificEnergyKjPerG,
            isExothermic = deltaHKj <= 0.0,
            stepLines = steps
        ) to null
    }

    fun computeBenzoicAcidCalibration(session: CalorimetrySession): Pair<BenzoicCalibrationResult?, String?> {
        val massG = parseDouble(session.calBenzoicMassText) ?: return null to "Enter benzoic acid mass (g)."
        if (massG <= 0.0) return null to "Mass must be positive."
        val qWireJ = (parseDouble(session.calBenzoicWireJText) ?: 0.0).coerceAtLeast(0.0)
        val deltaT = parseDouble(session.calBenzoicDeltaTText) ?: return null to "Enter measured ΔT (°C)."
        if (deltaT <= 0.0) return null to "Measured ΔT for benzoic acid combustion must be > 0 °C."

        val qSampleJ = abs(NIST_BENZOIC_ACID_DH_KJ_PER_G) * 1000.0 * massG
        val cBombJPerC = (qSampleJ + qWireJ) / deltaT
        val cBombKjPerC = cBombJPerC / 1000.0

        val steps = listOf(
            "q_benzoic = |ΔU_std| × m = 26,434 J/g × ${formatNum(massG, 4)} g = ${formatNum(qSampleJ, 1)} J",
            "q_total = q_benzoic + q_wire = ${formatNum(qSampleJ, 1)} + ${formatNum(qWireJ, 1)} = ${formatNum(qSampleJ + qWireJ, 1)} J",
            "C_bomb = q_total / ΔT = ${formatNum(qSampleJ + qWireJ, 1)} / ${formatNum(deltaT, 3)} = ${formatNum(cBombJPerC, 1)} J/°C (${formatNum(cBombKjPerC, 3)} kJ/°C)"
        )

        return BenzoicCalibrationResult(
            massG = massG,
            qSampleJ = qSampleJ,
            qWireJ = qWireJ,
            deltaTC = deltaT,
            cBombJPerC = cBombJPerC,
            cBombKjPerC = cBombKjPerC,
            stepLines = steps
        ) to null
    }

    fun computeHotColdWaterCalibration(session: CalorimetrySession): Pair<WaterMixCalibrationResult?, String?> {
        val mCold = parseDouble(session.calColdMassText) ?: return null to "Enter cold water mass (g)."
        val tCold = parseDouble(session.calColdTempText) ?: return null to "Enter cold water temperature (°C)."
        val mHot = parseDouble(session.calHotMassText) ?: return null to "Enter hot water mass (g)."
        val tHot = parseDouble(session.calHotTempText) ?: return null to "Enter hot water temperature (°C)."
        val tFinal = parseDouble(session.calFinalTempText) ?: return null to "Enter final equilibrium temperature (°C)."

        if (mCold <= 0.0 || mHot <= 0.0) return null to "Water masses must be positive."
        if (tHot <= tCold) return null to "Hot water temperature must be higher than cold water temperature."
        if (tFinal <= tCold) return null to "Final temperature must be greater than cold water temperature."
        if (tFinal >= tHot) return null to "Final temperature must be lower than hot water temperature."

        val qLostByHot = mHot * WATER_CP_J_PER_G_C * (tHot - tFinal)
        val qGainedByCold = mCold * WATER_CP_J_PER_G_C * (tFinal - tCold)
        val dTCold = tFinal - tCold
        val cCalJPerC = (qLostByHot - qGainedByCold) / dTCold

        val steps = listOf(
            "q_hot lost = m_hot·c_w·(T_hot − T_f) = ${formatNum(mHot, 1)} × 4.184 × ${formatNum(tHot - tFinal, 2)} = ${formatNum(qLostByHot, 1)} J",
            "q_cold gained = m_cold·c_w·(T_f − T_cold) = ${formatNum(mCold, 1)} × 4.184 × ${formatNum(dTCold, 2)} = ${formatNum(qGainedByCold, 1)} J",
            "C_cal = (q_hot − q_cold) / (T_f − T_cold) = ${formatNum(qLostByHot - qGainedByCold, 1)} / ${formatNum(dTCold, 2)} = ${formatNum(cCalJPerC, 2)} J/°C"
        )

        return WaterMixCalibrationResult(
            mColdG = mCold,
            tColdC = tCold,
            mHotG = mHot,
            tHotC = tHot,
            tFinalC = tFinal,
            cCalJPerC = cCalJPerC,
            isNegativeWarning = cCalJPerC < 0.0,
            stepLines = steps
        ) to null
    }

    fun computeCoolingCurveCorrection(
        rows: List<ThermogramPointRow>,
        mixingTimeRaw: String
    ): Pair<CoolingCurveResult?, String?> {
        val t0 = parseDouble(mixingTimeRaw) ?: return null to "Enter mixing time t₀."
        val parsed = rows.mapNotNull { row ->
            val t = parseDouble(row.timeText) ?: return@mapNotNull null
            val temp = parseDouble(row.tempText) ?: return@mapNotNull null
            ThermogramPoint(time = t, temp = temp, isPre = t < t0, skipped = row.skipped)
        }.sortedBy { it.time }

        val pre = parsed.filter { it.isPre && !it.skipped }
        val post = parsed.filter { !it.isPre && !it.skipped }

        if (pre.size < 2) return null to "Need at least 2 unskipped pre-mixing points (t < t₀ = ${formatNum(t0, 1)})."
        if (post.size < 2) return null to "Need at least 2 unskipped post-mixing points (t ≥ t₀ = ${formatNum(t0, 1)})."

        val preLine = linearRegression(pre.map { it.time }, pre.map { it.temp })
            ?: return null to "Pre-mixing points need at least 2 distinct timestamps."
        val postLine = linearRegression(post.map { it.time }, post.map { it.temp })
            ?: return null to "Post-mixing points need at least 2 distinct timestamps."

        val tPre0 = preLine.eval(t0)
        val tPost0 = postLine.eval(t0)
        val deltaTCorr = tPost0 - tPre0

        return CoolingCurveResult(
            mixingTimeT0 = t0,
            preLine = preLine,
            postLine = postLine,
            tPreAtT0 = tPre0,
            tPostAtT0 = tPost0,
            deltaTCorr = deltaTCorr,
            allPoints = parsed,
            preCount = pre.size,
            postCount = post.size
        ) to null
    }

    fun parseThermogramCsv(raw: String): List<ThermogramPointRow> {
        val out = mutableListOf<ThermogramPointRow>()
        raw.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) return@forEach
            val tokens = trimmed.split(Regex("[,;\\t\\s]+")).filter { it.isNotBlank() }
            if (tokens.size < 2) return@forEach
            val tVal = tokens[0].replace(',', '.').toDoubleOrNull() ?: return@forEach
            val tempVal = tokens[1].replace(',', '.').toDoubleOrNull() ?: return@forEach
            if (!tVal.isFinite() || !tempVal.isFinite()) return@forEach
            out.add(ThermogramPointRow(timeText = formatNum(tVal, 3), tempText = formatNum(tempVal, 3)))
        }
        return out
    }

    private fun linearRegression(xs: List<Double>, ys: List<Double>): OlsLine? {
        val n = xs.size
        if (n < 2 || ys.size != n) return null
        val mx = xs.average()
        val my = ys.average()
        var sxx = 0.0
        var sxy = 0.0
        var syy = 0.0
        for (i in 0 until n) {
            val dx = xs[i] - mx
            val dy = ys[i] - my
            sxx += dx * dx
            sxy += dx * dy
            syy += dy * dy
        }
        if (sxx <= 1e-18) return null
        val slope = sxy / sxx
        val intercept = my - slope * mx
        val r2 = if (syy <= 1e-18) {
            1.0
        } else {
            var rss = 0.0
            for (i in 0 until n) {
                val r = ys[i] - (slope * xs[i] + intercept)
                rss += r * r
            }
            (1.0 - rss / syy).coerceIn(0.0, 1.0)
        }
        return if (slope.isFinite() && intercept.isFinite()) OlsLine(slope, intercept, r2) else null
    }
}
