package com.example.ui.calculators.adsorption

import com.example.ui.calculators.calibration.CalibrationSession
import com.example.ui.calculators.calibration.FitType
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max

/**
 * Pure, unit-testable math & regression engine for Adsorption, Photocatalytic Degradation,
 * and shared absorbance-to-concentration conversions.
 */
object AdsorptionMathEngine {

    /**
     * Converts absorbance A to concentration C using A = mC + b and dilution factor DF:
     * C = max(0.0, ((A - b) / m) * DF)
     */
    fun absorbanceToConcentration(
        absorbance: Double,
        slope: Double,
        intercept: Double,
        dilutionFactor: Double = 1.0
    ): Double? {
        if (!absorbance.isFinite() || !slope.isFinite() || !intercept.isFinite() || !dilutionFactor.isFinite()) {
            return null
        }
        if (abs(slope) < 1e-12 || dilutionFactor <= 0.0) return null
        val raw = ((absorbance - intercept) / slope) * dilutionFactor
        if (!raw.isFinite()) return null
        return max(0.0, raw)
    }

    /**
     * Computes standard ordinary least squares linear regression y = m*x + b and R^2.
     */
    fun linearRegression(xs: List<Double>, ys: List<Double>): LinearRegressionStats? {
        val n = minOf(xs.size, ys.size)
        if (n < 2) return null

        val pairs = (0 until n).mapNotNull { i ->
            val x = xs[i]
            val y = ys[i]
            if (x.isFinite() && y.isFinite()) x to y else null
        }
        if (pairs.size < 2) return null

        val meanX = pairs.sumOf { it.first } / pairs.size
        val meanY = pairs.sumOf { it.second } / pairs.size

        var ssXX = 0.0
        var ssYY = 0.0
        var ssXY = 0.0
        for ((x, y) in pairs) {
            val dx = x - meanX
            val dy = y - meanY
            ssXX += dx * dx
            ssYY += dy * dy
            ssXY += dx * dy
        }

        if (ssXX <= 1e-18) return null
        val slope = ssXY / ssXX
        val intercept = meanY - slope * meanX
        val rSquared = when {
            ssYY <= 1e-18 -> 1.0
            else -> ((ssXY * ssXY) / (ssXX * ssYY)).coerceIn(0.0, 1.0)
        }

        return LinearRegressionStats(
            slope = slope,
            intercept = intercept,
            rSquared = rSquared,
            count = pairs.size
        )
    }

    /**
     * Extracts linear parameters (m, b, R^2) directly from an existing CalibrationSession
     * saved by the Calibration Curve tool.
     */
    fun extractLinearCalibration(session: CalibrationSession): SavedLinearCurveOption? {
        val pts = session.points
        if (pts.size < 2) return null
        val fit = linearRegression(pts.map { it.x }, pts.map { it.y }) ?: return null
        val approximated = session.fitType != FitType.LINEAR || session.transformX || session.transformY
        return SavedLinearCurveOption(
            id = session.id,
            name = session.name,
            slope = fit.slope,
            intercept = fit.intercept,
            rSquared = fit.rSquared,
            pointCount = pts.size,
            originalFitLabel = session.fitType.displayName,
            isApproximatedLinear = approximated
        )
    }

    fun resolveConcentration(
        rawValue: Double?,
        dfOverride: Double?,
        calibration: CalibrationConfig
    ): Pair<Double?, Double> {
        val dfUsed = dfOverride?.takeIf { it.isFinite() && it > 0.0 } ?: calibration.defaultDf
        if (rawValue == null || !rawValue.isFinite()) return null to dfUsed
        return if (calibration.isAbsorbanceMode) {
            val m = calibration.slope ?: return null to dfUsed
            val c = absorbanceToConcentration(
                absorbance = rawValue,
                slope = m,
                intercept = calibration.intercept,
                dilutionFactor = dfUsed
            )
            c to dfUsed
        } else {
            max(0.0, rawValue) to 1.0
        }
    }

    fun computeRemovalPercent(c0: Double?, cSample: Double?): Double? {
        if (c0 == null || cSample == null || !c0.isFinite() || !cSample.isFinite() || c0 <= 0.0) {
            return null
        }
        return ((c0 - cSample) / c0) * 100.0
    }

    fun computeCapacityMgPerG(c0: Double?, cSample: Double?, volumeL: Double, massG: Double): Double? {
        if (c0 == null || cSample == null || !c0.isFinite() || !cSample.isFinite()) return null
        if (!volumeL.isFinite() || !massG.isFinite() || volumeL <= 0.0 || massG <= 0.0) return null
        return ((c0 - cSample) * volumeL) / massG
    }

    fun computeKineticRows(
        inputs: List<KineticRowInput>,
        c0: Double?,
        volumeL: Double,
        massG: Double,
        calibration: CalibrationConfig
    ): List<ComputedKineticRow> {
        return inputs.map { row ->
            val t = row.timeInput.toDoubleOrNull()
            val measured = row.measuredInput.toDoubleOrNull()
            val dfOverride = row.dfOverrideInput.toDoubleOrNull()
            val (ct, dfUsed) = resolveConcentration(measured, dfOverride, calibration)
            val removal = computeRemovalPercent(c0, ct)
            val qt = computeCapacityMgPerG(c0, ct, volumeL, massG)
            val isValid = t != null && t.isFinite() && t >= 0.0 && ct != null && ct.isFinite()
            ComputedKineticRow(
                id = row.id,
                time = t ?: Double.NaN,
                measuredValue = measured ?: Double.NaN,
                dfUsed = dfUsed,
                ct = ct ?: Double.NaN,
                removalPercent = removal,
                qtMgPerG = qt,
                isValid = isValid
            )
        }.sortedBy { if (it.time.isFinite()) it.time else Double.MAX_VALUE }
    }

    fun computeIsothermRows(
        inputs: List<IsothermRowInput>,
        volumeL: Double,
        massG: Double,
        calibration: CalibrationConfig
    ): List<ComputedIsothermRow> {
        return inputs.map { row ->
            val c0 = row.c0Input.toDoubleOrNull()
            val measured = row.measuredCeOrAeInput.toDoubleOrNull()
            val dfOverride = row.dfOverrideInput.toDoubleOrNull()
            val (ce, dfUsed) = resolveConcentration(measured, dfOverride, calibration)
            val removal = computeRemovalPercent(c0, ce)
            val qe = computeCapacityMgPerG(c0, ce, volumeL, massG)
            val isValid = c0 != null && c0.isFinite() && c0 > 0.0 && ce != null && ce.isFinite()
            ComputedIsothermRow(
                id = row.id,
                c0 = c0 ?: Double.NaN,
                measuredValue = measured ?: Double.NaN,
                dfUsed = dfUsed,
                ce = ce ?: Double.NaN,
                removalPercent = removal,
                qeMgPerG = qe,
                isValid = isValid
            )
        }.sortedBy { if (it.c0.isFinite()) it.c0 else Double.MAX_VALUE }
    }

    /**
     * Fits Kinetics / Degradation models when at least 3 valid points exist:
     * 1. Photocatalysis / PFO Decay: ln(C0 / Ct) = k_app * t
     * 2. Pseudo-Second-Order (Ho & McKay): t / qt = 1 / (k2 * qe^2) + (1 / qe) * t
     * 3. Lagergren Pseudo-First-Order: ln(qe - qt) = ln(qe) - k1 * t
     */
    fun fitKineticsModels(
        rows: List<ComputedKineticRow>,
        c0: Double?,
        massG: Double
    ): KineticsFitSummary {
        val validRows = rows.filter { it.isValid }
        if (validRows.size < 3) return KineticsFitSummary()

        // 1. Photocatalysis / PFO Decay: ln(C0 / Ct) vs t
        val pfoDecayFit: PfoDecayFit? = if (c0 != null && c0 > 0.0) {
            val pts = validRows.filter { it.time >= 0.0 && it.ct > 0.0 }
            if (pts.size >= 3) {
                val xs = pts.map { it.time }
                val ys = pts.map { ln(c0 / it.ct) }
                linearRegression(xs, ys)?.let { reg ->
                    val kApp = reg.slope
                    val halfLife = if (kApp > 1e-12) ln(2.0) / kApp else null
                    PfoDecayFit(
                        kApp = kApp,
                        intercept = reg.intercept,
                        halfLife = halfLife,
                        rSquared = reg.rSquared,
                        validCount = reg.count
                    )
                }
            } else null
        } else null

        // 2. Pseudo-Second-Order (Ho & McKay): t / qt vs t
        val psoFit: PsoAdsorptionFit? = if (massG > 0.0) {
            val pts = validRows.filter { it.time > 0.0 && (it.qtMgPerG ?: 0.0) > 1e-12 }
            if (pts.size >= 3) {
                val xs = pts.map { it.time }
                val ys = pts.map { it.time / it.qtMgPerG!! }
                linearRegression(xs, ys)?.let { reg ->
                    val qeCalc = if (abs(reg.slope) > 1e-12) 1.0 / reg.slope else null
                    val k2 = if (abs(reg.intercept) > 1e-12) (reg.slope * reg.slope) / reg.intercept else null
                    PsoAdsorptionFit(
                        k2 = k2,
                        qeCalc = qeCalc,
                        slope = reg.slope,
                        intercept = reg.intercept,
                        rSquared = reg.rSquared,
                        validCount = reg.count
                    )
                }
            } else null
        } else null

        // 3. Lagergren Pseudo-First-Order: ln(qe_exp - qt) vs t
        val lagergrenFit: LagergrenPfoFit? = if (massG > 0.0) {
            val qtRows = validRows.filter { it.qtMgPerG != null && it.qtMgPerG.isFinite() }
            val qeExp = qtRows.maxOfOrNull { it.qtMgPerG!! }
            if (qeExp != null && qeExp > 0.0) {
                val pts = qtRows.filter { it.time >= 0.0 && (qeExp - it.qtMgPerG!!) > 1e-12 }
                if (pts.size >= 3) {
                    val xs = pts.map { it.time }
                    val ys = pts.map { ln(qeExp - it.qtMgPerG!!) }
                    linearRegression(xs, ys)?.let { reg ->
                        val k1 = -reg.slope
                        val qeCalc = runCatching { exp(reg.intercept) }.getOrNull()?.takeIf { it.isFinite() }
                        LagergrenPfoFit(
                            k1 = k1,
                            qeExp = qeExp,
                            qeCalc = qeCalc,
                            intercept = reg.intercept,
                            rSquared = reg.rSquared,
                            validCount = reg.count
                        )
                    }
                } else null
            } else null
        } else null

        val candidates = buildList {
            pfoDecayFit?.let { add(KineticsModelType.PFO_DECAY to it.rSquared) }
            psoFit?.let { add(KineticsModelType.PSO_ADSORPTION to it.rSquared) }
            lagergrenFit?.let { add(KineticsModelType.LAGERGREN_PFO to it.rSquared) }
        }
        val bestModel = candidates.maxByOrNull { it.second }?.first

        return KineticsFitSummary(
            pfoDecay = pfoDecayFit,
            psoAdsorption = psoFit,
            lagergrenPfo = lagergrenFit,
            bestModel = bestModel
        )
    }

    /**
     * Fits Isotherm models when at least 3 valid points exist:
     * 1. Langmuir: Ce / qe = 1 / (qmax * KL) + Ce / qmax
     * 2. Freundlich: ln(qe) = ln(KF) + (1/n) * ln(Ce)
     */
    fun fitIsothermModels(
        rows: List<ComputedIsothermRow>,
        massG: Double
    ): IsothermFitSummary {
        if (massG <= 0.0) return IsothermFitSummary()
        val pts = rows.filter { it.isValid && it.ce > 0.0 && (it.qeMgPerG ?: 0.0) > 0.0 }
        if (pts.size < 3) return IsothermFitSummary()

        val c0Max = pts.maxOfOrNull { it.c0 }

        // 1. Langmuir linear form: Ce/qe vs Ce
        val langmuirFit: LangmuirFit? = linearRegression(
            xs = pts.map { it.ce },
            ys = pts.map { it.ce / it.qeMgPerG!! }
        )?.let { reg ->
            val qMax = if (abs(reg.slope) > 1e-12) 1.0 / reg.slope else null
            val kL = if (abs(reg.intercept) > 1e-12) reg.slope / reg.intercept else null
            val rL = if (kL != null && c0Max != null && abs(1.0 + kL * c0Max) > 1e-12) {
                1.0 / (1.0 + kL * c0Max)
            } else null
            val favorability = classifySeparationFactor(rL)
            LangmuirFit(
                qMax = qMax,
                kL = kL,
                rL = rL,
                favorabilityLabel = favorability,
                slope = reg.slope,
                intercept = reg.intercept,
                rSquared = reg.rSquared,
                validCount = reg.count
            )
        }

        // 2. Freundlich linear form: ln(qe) vs ln(Ce)
        val freundlichFit: FreundlichFit? = linearRegression(
            xs = pts.map { ln(it.ce) },
            ys = pts.map { ln(it.qeMgPerG!!) }
        )?.let { reg ->
            val invN = reg.slope
            val n = if (abs(invN) > 1e-12) 1.0 / invN else null
            val kF = runCatching { exp(reg.intercept) }.getOrNull()?.takeIf { it.isFinite() }
            FreundlichFit(
                kF = kF,
                invN = invN,
                n = n,
                interceptLnKf = reg.intercept,
                rSquared = reg.rSquared,
                validCount = reg.count
            )
        }

        val candidates = buildList {
            langmuirFit?.let { add(IsothermModelType.LANGMUIR to it.rSquared) }
            freundlichFit?.let { add(IsothermModelType.FREUNDLICH to it.rSquared) }
        }
        val bestModel = candidates.maxByOrNull { it.second }?.first

        return IsothermFitSummary(
            langmuir = langmuirFit,
            freundlich = freundlichFit,
            bestModel = bestModel
        )
    }

    fun classifySeparationFactor(rL: Double?): String {
        if (rL == null || !rL.isFinite()) return "Indeterminate"
        return when {
            rL > 1.0 -> "Unfavorable (Rₗ > 1)"
            abs(rL - 1.0) < 1e-6 -> "Linear (Rₗ = 1)"
            rL > 0.0 -> "Favorable (0 < Rₗ < 1)"
            else -> "Irreversible (Rₗ ≤ 0)"
        }
    }

    /** Evaluates nonlinear Langmuir isotherm qe = (qmax * KL * Ce) / (1 + KL * Ce). */
    fun predictLangmuirQe(ce: Double, fit: LangmuirFit): Double? {
        val qMax = fit.qMax ?: return null
        val kL = fit.kL ?: return null
        if (ce < 0.0 || !qMax.isFinite() || !kL.isFinite()) return null
        val denom = 1.0 + kL * ce
        if (abs(denom) < 1e-12) return null
        return (qMax * kL * ce) / denom
    }

    /** Evaluates nonlinear Freundlich isotherm qe = KF * Ce^(1/n). */
    fun predictFreundlichQe(ce: Double, fit: FreundlichFit): Double? {
        val kF = fit.kF ?: return null
        if (ce <= 0.0 || !kF.isFinite()) return null
        val y = kF * Math.pow(ce, fit.invN)
        return y.takeIf { it.isFinite() }
    }

    fun formatValue(value: Double?, decimals: Int = 3): String {
        if (value == null || !value.isFinite()) return "—"
        val absVal = abs(value)
        val symbols = DecimalFormatSymbols(Locale.US)
        return if (absVal >= 10000.0 || (absVal > 0.0 && absVal < 0.001)) {
            DecimalFormat("0.###E0", symbols).format(value)
        } else {
            val pattern = "#,##0." + "#".repeat(decimals)
            DecimalFormat(pattern, symbols).format(value)
        }
    }

    fun formatR2(r2: Double?): String {
        if (r2 == null || !r2.isFinite()) return "—"
        return String.format(Locale.US, "%.4f", r2)
    }
}
