package com.example.ui.calculators.physical.realgas

import java.util.Locale
import kotlin.math.exp
import kotlin.math.ln

const val CC_KJ_PER_KCAL = 4.184
const val CC_STANDARD_ATM_MBAR = 1013.25

enum class CcMode(val label: String) {
    VACUUM_BP("Vacuum BP (T₂)"),
    TARGET_VACUUM("Target Vacuum (P₂)"),
    FIT_DHVAP("Find ΔHvap")
}

enum class CcPressureUnit(val label: String, val shortLabel: String, val toMbarFactor: Double) {
    MBAR("mbar", "mbar", 1.0),
    MMHG("mmHg (Torr)", "mmHg", CC_STANDARD_ATM_MBAR / 760.0),
    KPA("kPa", "kPa", 10.0),
    ATM("atm", "atm", CC_STANDARD_ATM_MBAR);

    fun toMbar(value: Double): Double = value * toMbarFactor
    fun fromMbar(mbar: Double): Double = mbar / toMbarFactor
}

data class LiquidVaporProperty(
    val id: String,
    val name: String,
    val deltaHvapKj: Double, // kJ/mol
    val normalTbC: Double,   // °C at 1 atm (1013.25 mbar = 760 mmHg)
    val isCustom: Boolean = false
)

val COMMON_LIQUIDS_CC = listOf(
    LiquidVaporProperty("water", "Water", 40.66, 100.0),
    LiquidVaporProperty("methanol", "Methanol", 35.21, 64.7),
    LiquidVaporProperty("ethanol", "Ethanol", 38.56, 78.4),
    LiquidVaporProperty("ipa", "IPA", 39.85, 82.6),
    LiquidVaporProperty("acetone", "Acetone", 29.10, 56.1),
    LiquidVaporProperty("acn", "Acetonitrile", 33.23, 81.6),
    LiquidVaporProperty("dcm", "DCM", 28.06, 39.6),
    LiquidVaporProperty("chloroform", "Chloroform", 29.24, 61.2),
    LiquidVaporProperty("etoac", "Ethyl Acetate", 31.94, 77.1),
    LiquidVaporProperty("thf", "THF", 29.81, 66.0),
    LiquidVaporProperty("hexane", "Hexane", 28.85, 68.7),
    LiquidVaporProperty("ether", "Diethyl Ether", 26.52, 34.6),
    LiquidVaporProperty("toluene", "Toluene", 33.18, 110.6),
    LiquidVaporProperty("dmf", "DMF", 42.20, 153.0),
    LiquidVaporProperty("dmso", "DMSO", 52.90, 189.0),
    LiquidVaporProperty("custom", "Custom", 40.66, 100.0, isCustom = true)
)

data class CcDataPoint(
    val id: Long,
    val tempText: String,
    val pressureText: String
)

data class RotavapGuide(
    val bathTempC: Double,
    val vaporTempC: Double,
    val condenserTempC: Double,
    val needsSubzeroChiller: Boolean
)

data class CcCalcResult(
    val mode: CcMode,
    val deltaHvapKj: Double,
    val p1Mbar: Double,
    val t1K: Double,
    val p2Mbar: Double,
    val t2K: Double,
    val deltaTempC: Double,
    val rotavapGuide: RotavapGuide,
    val stepByStepMath: String
)

data class CcFitPoint(
    val tempK: Double,
    val pressureMbar: Double,
    val invT1000: Double, // 1000 / T(K)
    val lnP: Double
)

data class CcFitResult(
    val points: List<CcFitPoint>,
    val slopePerK: Double,     // d(ln P) / d(1/T)
    val intercept: Double,
    val deltaHvapKj: Double,
    val deltaHvapKcal: Double,
    val rSquared: Double,
    val predictedNormalBpC: Double?,
    val isTwoPointExact: Boolean,
    val stepByStepMath: String
)

object ClausiusClapeyronEngine {

    fun vaporPressureMbarAtT(tK: Double, t1K: Double, p1Mbar: Double, deltaHvapKj: Double): Double? {
        if (tK <= 0.0 || t1K <= 0.0 || p1Mbar <= 0.0 || deltaHvapKj <= 0.0) return null
        val dHJ = deltaHvapKj * 1000.0
        val exponent = -(dHJ / REAL_GAS_R_JOULE) * ((1.0 / tK) - (1.0 / t1K))
        if (exponent > 50.0) return null
        return (p1Mbar * exp(exponent)).takeIf { it.isFinite() && it > 0.0 }
    }

    fun solveVacuumBoilingPoint(
        deltaHvapKj: Double,
        p1Mbar: Double,
        t1K: Double,
        p2Mbar: Double
    ): Pair<CcCalcResult?, String?> {
        if (!deltaHvapKj.isFinite() || !p1Mbar.isFinite() || !t1K.isFinite() || !p2Mbar.isFinite()) {
            return null to "Enter valid numeric values."
        }
        if (deltaHvapKj <= 0.0 || p1Mbar <= 0.0 || t1K <= 0.0 || p2Mbar <= 0.0) {
            return null to "Enter positive ΔHvap, P₁, T₁ (> 0 K), and P₂."
        }
        val dHJ = deltaHvapKj * 1000.0
        val lnRatio = ln(p2Mbar / p1Mbar)
        val invT2 = (1.0 / t1K) - ((REAL_GAS_R_JOULE / dHJ) * lnRatio)
        if (!invT2.isFinite() || invT2 <= 0.0) {
            return null to "Pressure is outside physically valid bounds."
        }
        val t2K = 1.0 / invT2
        val t2C = t2K - 273.15
        val t1C = t1K - 273.15
        val deltaT = t1C - t2C

        val guide = RotavapGuide(
            bathTempC = t2C + 20.0,
            vaporTempC = t2C,
            condenserTempC = t2C - 20.0,
            needsSubzeroChiller = (t2C - 20.0) < 0.0
        )

        val f = RealGasesEngine::formatFixed
        val math = buildString {
            appendLine("1/T₂ = 1/T₁ − (R / ΔH_vap) · ln(P₂ / P₁)")
            appendLine("P₁ = ${f(p1Mbar, 2)} mbar at T₁ = ${f(t1C, 2)} °C (${f(t1K, 2)} K)")
            appendLine("P₂ = ${f(p2Mbar, 2)} mbar (${f(CcPressureUnit.MMHG.fromMbar(p2Mbar), 2)} mmHg)")
            appendLine("ln(P₂/P₁) = ${f(lnRatio, 4)}")
            appendLine("T₂ = ${f(t2K, 2)} K = ${f(t2C, 2)} °C")
            append("ΔT boiling point shift = ${String.format(Locale.US, "%.1f", deltaT)} °C")
        }

        return CcCalcResult(
            mode = CcMode.VACUUM_BP,
            deltaHvapKj = deltaHvapKj,
            p1Mbar = p1Mbar,
            t1K = t1K,
            p2Mbar = p2Mbar,
            t2K = t2K,
            deltaTempC = deltaT,
            rotavapGuide = guide,
            stepByStepMath = math
        ) to null
    }

    fun solveTargetVacuum(
        deltaHvapKj: Double,
        p1Mbar: Double,
        t1K: Double,
        t2K: Double
    ): Pair<CcCalcResult?, String?> {
        if (!deltaHvapKj.isFinite() || !p1Mbar.isFinite() || !t1K.isFinite() || !t2K.isFinite()) {
            return null to "Enter valid numeric values."
        }
        if (deltaHvapKj <= 0.0 || p1Mbar <= 0.0 || t1K <= 0.0 || t2K <= 0.0) {
            return null to "Enter positive ΔHvap, P₁, T₁ (> 0 K), and T₂ (> 0 K)."
        }
        val p2Mbar = vaporPressureMbarAtT(t2K, t1K, p1Mbar, deltaHvapKj)
            ?: return null to "Calculated pressure exceeds numeric bounds."
        val t1C = t1K - 273.15
        val t2C = t2K - 273.15
        val deltaT = t1C - t2C

        val guide = RotavapGuide(
            bathTempC = t2C + 20.0,
            vaporTempC = t2C,
            condenserTempC = t2C - 20.0,
            needsSubzeroChiller = (t2C - 20.0) < 0.0
        )

        val f = RealGasesEngine::formatFixed
        val dHJ = deltaHvapKj * 1000.0
        val expTerm = -(dHJ / REAL_GAS_R_JOULE) * ((1.0 / t2K) - (1.0 / t1K))
        val math = buildString {
            appendLine("ln(P₂/P₁) = −(ΔH_vap / R) · (1/T₂ − 1/T₁)")
            appendLine("T₁ = ${f(t1C, 2)} °C (${f(t1K, 2)} K), T₂ = ${f(t2C, 2)} °C (${f(t2K, 2)} K)")
            appendLine("Exponent = ${f(expTerm, 4)}")
            appendLine("P₂ = ${f(p2Mbar, 2)} mbar")
            appendLine("   = ${f(CcPressureUnit.MMHG.fromMbar(p2Mbar), 2)} mmHg (Torr)")
            append("   = ${f(CcPressureUnit.KPA.fromMbar(p2Mbar), 2)} kPa")
        }

        return CcCalcResult(
            mode = CcMode.TARGET_VACUUM,
            deltaHvapKj = deltaHvapKj,
            p1Mbar = p1Mbar,
            t1K = t1K,
            p2Mbar = p2Mbar,
            t2K = t2K,
            deltaTempC = deltaT,
            rotavapGuide = guide,
            stepByStepMath = math
        ) to null
    }

    fun fitEnthalpyOfVaporization(rawPoints: List<Pair<Double, Double>>): Pair<CcFitResult?, String?> {
        // rawPoints: List of (tempKelvin, pressureMbar)
        val valid = rawPoints.filter { (tK, p) ->
            tK.isFinite() && p.isFinite() && tK > 0.0 && p > 0.0
        }
        if (valid.size < 2) {
            return null to "Enter at least 2 valid (T, P) points with T > 0 K and P > 0."
        }
        val fitPts = valid.map { (tK, p) ->
            CcFitPoint(
                tempK = tK,
                pressureMbar = p,
                invT1000 = 1000.0 / tK,
                lnP = ln(p)
            )
        }.sortedBy { it.invT1000 }

        val xs = fitPts.map { 1.0 / it.tempK }
        val ys = fitPts.map { it.lnP }
        val n = xs.size.toDouble()
        val meanX = xs.sum() / n
        val meanY = ys.sum() / n

        var sXX = 0.0
        var sXY = 0.0
        var sYY = 0.0
        for (i in xs.indices) {
            val dx = xs[i] - meanX
            val dy = ys[i] - meanY
            sXX += dx * dx
            sXY += dx * dy
            sYY += dy * dy
        }
        if (sXX <= 1e-18) {
            return null to "Points must span at least two distinct temperatures."
        }

        val slope = sXY / sXX // -(ΔHvap / R)
        val intercept = meanY - slope * meanX

        val dHJ = -slope * REAL_GAS_R_JOULE
        val dHKj = dHJ / 1000.0
        val dHKcal = dHKj / CC_KJ_PER_KCAL

        var ssRes = 0.0
        for (i in xs.indices) {
            val pred = slope * xs[i] + intercept
            val err = ys[i] - pred
            ssRes += err * err
        }
        val r2 = if (sYY <= 1e-18) 1.0 else (1.0 - ssRes / sYY).coerceIn(0.0, 1.0)

        val predNormalBpC = if (slope < 0.0) {
            val invTb = (ln(CC_STANDARD_ATM_MBAR) - intercept) / slope
            if (invTb > 0.0) (1.0 / invTb) - 273.15 else null
        } else null

        val f = RealGasesEngine::formatFixed
        val math = buildString {
            appendLine("Linear fit: ln(P/mbar) = m·(1/T) + b   (N = ${fitPts.size})")
            appendLine("Slope m = −ΔH_vap/R = ${f(slope, 1)} K")
            appendLine("Intercept b = ${f(intercept, 4)}")
            appendLine("ΔH_vap = −m × 8.31446 J/(mol·K) = ${f(dHKj, 2)} kJ/mol (${f(dHKcal, 2)} kcal/mol)")
            append("R² = ${f(r2, 5)}" + if (fitPts.size == 2) " (exact 2-point fit)" else "")
        }

        return CcFitResult(
            points = fitPts,
            slopePerK = slope,
            intercept = intercept,
            deltaHvapKj = dHKj,
            deltaHvapKcal = dHKcal,
            rSquared = r2,
            predictedNormalBpC = predNormalBpC,
            isTwoPointExact = fitPts.size == 2,
            stepByStepMath = math
        ) to null
    }

    /** Realistic experimental vapor-pressure points for Ethanol (5 points, ~35–78 °C). */
    fun sampleFitPoints(tempUnit: GasTempUnit, pressureUnit: CcPressureUnit): List<CcDataPoint> {
        val ethanolCAndMmHg = listOf(
            35.0 to 103.0,
            45.0 to 173.0,
            55.0 to 281.0,
            65.0 to 439.0,
            78.4 to 760.0
        )
        return ethanolCAndMmHg.mapIndexed { idx, (tC, mmHg) ->
            val tVal = tempUnit.fromKelvin(tC + 273.15)
            val pMbar = CcPressureUnit.MMHG.toMbar(mmHg)
            val pVal = pressureUnit.fromMbar(pMbar)
            CcDataPoint(
                id = (idx + 1).toLong(),
                tempText = String.format(Locale.US, "%.1f", tVal),
                pressureText = String.format(Locale.US, if (pressureUnit == CcPressureUnit.ATM) "%.3f" else "%.1f", pVal)
            )
        }
    }
}
