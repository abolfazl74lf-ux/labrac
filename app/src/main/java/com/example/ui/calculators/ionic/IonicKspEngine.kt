package com.example.ui.calculators.ionic

import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow

enum class KspSubMode(val label: String) {
    SOLUBILITY("Real vs. Ideal Solubility"),
    PRECIPITATION("Precipitation Check")
}

enum class CommonIonType(val label: String) {
    NONE("None"),
    CATION("Cation [M]"),
    ANION("Anion [X]")
}

enum class SaturationStatus(val headline: String, val detail: String) {
    SUPERSATURATED("Precipitate Forms", "Supersaturated (IAP > Ksp, SI > 0)"),
    EQUILIBRIUM("At Saturation Equilibrium", "Near equilibrium (IAP ≈ Ksp, SI ≈ 0)"),
    UNDERSATURATED("No Precipitate", "Undersaturated (IAP < Ksp, SI < 0)")
}

data class SparinglySolubleSalt(
    val id: String,
    val formula: String,
    val name: String,
    val cationSymbol: String,
    val anionSymbol: String,
    val stoichA: Int,
    val stoichB: Int,
    val chargePlus: Int,
    val chargeMinus: Int,
    val ksp25C: Double,
    val molarMassGPerMol: Double
) {
    val dissociationText: String
        get() {
            val left = if (stoichA == 1) cationSymbol else "$stoichA $cationSymbol"
            val right = if (stoichB == 1) anionSymbol else "$stoichB $anionSymbol"
            return "$left + $right"
        }
}

data class KspCurvePoint(
    val iBgM: Double,
    val realSolubilityM: Double,
    val realSolubilityMgL: Double
)

data class KspSolubilityResult(
    val salt: SparinglySolubleSalt,
    val constants: IonicConstants,
    val idealSolubilityM: Double,
    val idealSolubilityMgL: Double,
    val realSolubilityM: Double,
    val realSolubilityMgL: Double,
    val percentChangeFromIdeal: Double,
    val totalIonicStrengthM: Double,
    val backgroundIonicStrengthM: Double,
    val commonIonM: Double,
    val gammaPlus: Double,
    val gammaMinus: Double,
    val iterations: Int,
    val converged: Boolean,
    val exceedsDaviesRange: Boolean,
    val effectLabel: String,
    val curvePoints: List<KspCurvePoint>
)

data class KspPrecipitationResult(
    val salt: SparinglySolubleSalt,
    val constants: IonicConstants,
    val cationM: Double,
    val anionM: Double,
    val totalIonicStrengthM: Double,
    val gammaPlus: Double,
    val gammaMinus: Double,
    val qsp: Double,
    val iap: Double,
    val saturationIndex: Double,
    val status: SaturationStatus,
    val exceedsDaviesRange: Boolean
)

object IonicKspCatalog {
    const val CUSTOM_SALT_ID = "custom"

    val salts: List<SparinglySolubleSalt> = listOf(
        SparinglySolubleSalt("agcl", "AgCl", "Silver chloride", "Ag⁺", "Cl⁻", 1, 1, 1, -1, 1.77e-10, 143.32),
        SparinglySolubleSalt("agbr", "AgBr", "Silver bromide", "Ag⁺", "Br⁻", 1, 1, 1, -1, 5.35e-13, 187.77),
        SparinglySolubleSalt("agi", "AgI", "Silver iodide", "Ag⁺", "I⁻", 1, 1, 1, -1, 8.52e-17, 234.77),
        SparinglySolubleSalt("ag2cro4", "Ag₂CrO₄", "Silver chromate", "Ag⁺", "CrO₄²⁻", 2, 1, 1, -2, 1.12e-12, 331.73),
        SparinglySolubleSalt("ag2so4", "Ag₂SO₄", "Silver sulfate", "Ag⁺", "SO₄²⁻", 2, 1, 1, -2, 1.20e-5, 311.80),
        SparinglySolubleSalt("baso4", "BaSO₄", "Barium sulfate", "Ba²⁺", "SO₄²⁻", 1, 1, 2, -2, 1.08e-10, 233.39),
        SparinglySolubleSalt("caso4", "CaSO₄", "Calcium sulfate", "Ca²⁺", "SO₄²⁻", 1, 1, 2, -2, 4.93e-5, 136.14),
        SparinglySolubleSalt("caco3", "CaCO₃", "Calcium carbonate", "Ca²⁺", "CO₃²⁻", 1, 1, 2, -2, 3.36e-9, 100.09),
        SparinglySolubleSalt("caf2", "CaF₂", "Calcium fluoride", "Ca²⁺", "F⁻", 1, 2, 2, -1, 3.45e-11, 78.07),
        SparinglySolubleSalt("caoh2", "Ca(OH)₂", "Calcium hydroxide", "Ca²⁺", "OH⁻", 1, 2, 2, -1, 5.02e-6, 74.09),
        SparinglySolubleSalt("pbcl2", "PbCl₂", "Lead(II) chloride", "Pb²⁺", "Cl⁻", 1, 2, 2, -1, 1.70e-5, 278.10),
        SparinglySolubleSalt("pbf2", "PbF₂", "Lead(II) fluoride", "Pb²⁺", "F⁻", 1, 2, 2, -1, 3.30e-8, 245.20),
        SparinglySolubleSalt("pbi2", "PbI₂", "Lead(II) iodide", "Pb²⁺", "I⁻", 1, 2, 2, -1, 9.80e-9, 461.01),
        SparinglySolubleSalt("pbso4", "PbSO₄", "Lead(II) sulfate", "Pb²⁺", "SO₄²⁻", 1, 1, 2, -2, 2.53e-8, 303.26),
        SparinglySolubleSalt("mgoh2", "Mg(OH)₂", "Magnesium hydroxide", "Mg²⁺", "OH⁻", 1, 2, 2, -1, 5.61e-12, 58.32),
        SparinglySolubleSalt("mgf2", "MgF₂", "Magnesium fluoride", "Mg²⁺", "F⁻", 1, 2, 2, -1, 5.16e-11, 62.30),
        SparinglySolubleSalt("feoh3", "Fe(OH)₃", "Iron(III) hydroxide", "Fe³⁺", "OH⁻", 1, 3, 3, -1, 2.79e-39, 106.87),
        SparinglySolubleSalt("aloh3", "Al(OH)₃", "Aluminum hydroxide", "Al³⁺", "OH⁻", 1, 3, 3, -1, 3.0e-34, 78.00),
        SparinglySolubleSalt("znoh2", "Zn(OH)₂", "Zinc hydroxide", "Zn²⁺", "OH⁻", 1, 2, 2, -1, 3.0e-17, 99.40),
        SparinglySolubleSalt("cuoh2", "Cu(OH)₂", "Copper(II) hydroxide", "Cu²⁺", "OH⁻", 1, 2, 2, -1, 2.2e-20, 97.56),
        SparinglySolubleSalt("nioh2", "Ni(OH)₂", "Nickel(II) hydroxide", "Ni²⁺", "OH⁻", 1, 2, 2, -1, 5.48e-16, 92.71),
        SparinglySolubleSalt("srso4", "SrSO₄", "Strontium sulfate", "Sr²⁺", "SO₄²⁻", 1, 1, 2, -2, 3.44e-7, 183.68),
        SparinglySolubleSalt("baco3", "BaCO₃", "Barium carbonate", "Ba²⁺", "CO₃²⁻", 1, 1, 2, -2, 2.58e-9, 197.34),
        SparinglySolubleSalt("mgco3", "MgCO₃", "Magnesium carbonate", "Mg²⁺", "CO₃²⁻", 1, 1, 2, -2, 6.82e-6, 84.31),
        SparinglySolubleSalt("ca3po42", "Ca₃(PO₄)₂", "Calcium phosphate", "Ca²⁺", "PO₄³⁻", 3, 2, 2, -3, 2.07e-33, 310.18)
    )

    private val saltMap = salts.associateBy { it.id }

    fun findSalt(id: String?): SparinglySolubleSalt? = id?.let { saltMap[it] }
}

object IonicKspEngine {

    fun resolveSalt(session: IonicSession): SparinglySolubleSalt {
        if (session.kspSaltId == IonicKspCatalog.CUSTOM_SALT_ID) {
            val a = session.safeKspCustomA().toIntOrNull()?.coerceIn(1, 5) ?: 1
            val b = session.safeKspCustomB().toIntOrNull()?.coerceIn(1, 5) ?: 1
            val zp = session.safeKspCustomZPlus().toIntOrNull()?.coerceIn(1, 4) ?: 1
            val zm = session.safeKspCustomZMinus().toIntOrNull()?.let { if (it > 0) -it else it }?.coerceIn(-4, -1) ?: -1
            val ksp = parseScientific(session.safeKspCustomKsp())?.takeIf { it > 0.0 } ?: 1.77e-10
            val mw = session.safeKspCustomMw().trim().replace(',', '.').toDoubleOrNull()?.takeIf { it > 0.0 } ?: 100.0
            val name = session.safeKspCustomName().trim().ifEmpty { "Custom Salt" }
            return SparinglySolubleSalt(
                id = IonicKspCatalog.CUSTOM_SALT_ID,
                formula = name,
                name = "Custom Salt",
                cationSymbol = "M${chargeSuperscript(zp)}",
                anionSymbol = "X${chargeSuperscript(zm)}",
                stoichA = a,
                stoichB = b,
                chargePlus = zp,
                chargeMinus = zm,
                ksp25C = ksp,
                molarMassGPerMol = mw
            )
        }
        return IonicKspCatalog.findSalt(session.kspSaltId) ?: IonicKspCatalog.salts.first()
    }

    /**
     * Solves (a*s + cM)^a * (b*s + cX)^b = targetKsp in log space via bisection.
     * Overflow- and underflow-safe across 50+ orders of magnitude of Ksp.
     */
    fun solveIdealSolubilityM(
        a: Int,
        b: Int,
        cM: Double,
        cX: Double,
        targetKsp: Double
    ): Double {
        if (targetKsp <= 0.0 || !targetKsp.isFinite()) return 0.0
        val logTarget = ln(targetKsp)
        val safeCm = cM.coerceAtLeast(0.0)
        val safeCx = cX.coerceAtLeast(0.0)

        fun fLog(s: Double): Double {
            val termM = a * s + safeCm
            val termX = b * s + safeCx
            if (termM <= 0.0 || termX <= 0.0) return Double.NEGATIVE_INFINITY
            return a * ln(termM) + b * ln(termX) - logTarget
        }

        // Exact shortcut when no common ion is present
        if (safeCm == 0.0 && safeCx == 0.0) {
            val denom = a.toDouble().pow(a) * b.toDouble().pow(b)
            val s = exp((logTarget - ln(denom)) / (a + b))
            return if (s.isFinite() && s > 0.0) s else 0.0
        }

        // Bracket in log10(s) space from 1e-45 to 1e3 M
        var loLog = -45.0
        var hiLog = 3.0
        if (fLog(10.0.pow(loLog)) >= 0.0) return 0.0
        while (fLog(10.0.pow(hiLog)) < 0.0 && hiLog < 12.0) {
            hiLog += 2.0
        }
        repeat(90) {
            val midLog = 0.5 * (loLog + hiLog)
            val fMid = fLog(10.0.pow(midLog))
            if (fMid >= 0.0) hiLog = midLog else loLog = midLog
        }
        val s = 10.0.pow(0.5 * (loLog + hiLog))
        return if (s.isFinite() && s > 0.0) s else 0.0
    }

    /**
     * Self-consistent iterative solver for activity-corrected solubility using Davies equation.
     */
    fun solveRealSolubility(
        salt: SparinglySolubleSalt,
        cMCommon: Double,
        cXCommon: Double,
        iBgM: Double,
        constants: IonicConstants,
        maxIter: Int = 30
    ): KspRealSolve {
        val a = salt.stoichA
        val b = salt.stoichB
        val safeBg = iBgM.coerceAtLeast(0.0)
        val safeCm = cMCommon.coerceAtLeast(0.0)
        val safeCx = cXCommon.coerceAtLeast(0.0)
        val commonI = 0.5 * (safeCm * salt.chargePlus * salt.chargePlus + safeCx * salt.chargeMinus * salt.chargeMinus)
        val idealS = solveIdealSolubilityM(a, b, safeCm, safeCx, salt.ksp25C)

        var sCurr = idealS
        var gammaPlus = 1.0
        var gammaMinus = 1.0
        var totalI = safeBg + commonI
        var iters = 0
        var converged = false

        for (i in 1..maxIter) {
            iters = i
            val iSalt = 0.5 * (
                (a * sCurr) * salt.chargePlus * salt.chargePlus +
                    (b * sCurr) * salt.chargeMinus * salt.chargeMinus
                )
            totalI = (safeBg + commonI + iSalt).coerceAtLeast(0.0)
            // Cap I used inside Davies at a safe limit so log(gamma) never diverges violently
            val iForGamma = totalI.coerceAtMost(2.5)
            gammaPlus = IonicEngine.activityCoefficient(
                ActiveActivityModel.DAVIES, salt.chargePlus, IonicCatalog.DEFAULT_KIELLAND_PM, iForGamma, constants
            ).coerceIn(1e-4, 5.0)
            gammaMinus = IonicEngine.activityCoefficient(
                ActiveActivityModel.DAVIES, salt.chargeMinus, IonicCatalog.DEFAULT_KIELLAND_PM, iForGamma, constants
            ).coerceIn(1e-4, 5.0)

            val logKCond = ln(salt.ksp25C) - a * ln(gammaPlus) - b * ln(gammaMinus)
            val kCond = exp(logKCond.coerceIn(-100.0, 40.0))
            val sNext = solveIdealSolubilityM(a, b, safeCm, safeCx, kCond)
            if (!sNext.isFinite()) break

            val damped = if (i == 1) sNext else 0.65 * sNext + 0.35 * sCurr
            val relDiff = if (damped > 0.0) abs(damped - sCurr) / damped else 0.0
            sCurr = damped
            if (relDiff < 1e-6) {
                converged = true
                break
            }
        }

        // Refresh final I and gammas at converged s
        val finalISalt = 0.5 * (
            (a * sCurr) * salt.chargePlus * salt.chargePlus +
                (b * sCurr) * salt.chargeMinus * salt.chargeMinus
            )
        totalI = (safeBg + commonI + finalISalt).coerceAtLeast(0.0)
        val iForGamma = totalI.coerceAtMost(2.5)
        gammaPlus = IonicEngine.activityCoefficient(
            ActiveActivityModel.DAVIES, salt.chargePlus, IonicCatalog.DEFAULT_KIELLAND_PM, iForGamma, constants
        ).coerceIn(1e-4, 5.0)
        gammaMinus = IonicEngine.activityCoefficient(
            ActiveActivityModel.DAVIES, salt.chargeMinus, IonicCatalog.DEFAULT_KIELLAND_PM, iForGamma, constants
        ).coerceIn(1e-4, 5.0)

        return KspRealSolve(
            idealS = idealS,
            realS = sCurr,
            totalI = totalI,
            gammaPlus = gammaPlus,
            gammaMinus = gammaMinus,
            iterations = iters,
            converged = converged
        )
    }

    data class KspRealSolve(
        val idealS: Double,
        val realS: Double,
        val totalI: Double,
        val gammaPlus: Double,
        val gammaMinus: Double,
        val iterations: Int,
        val converged: Boolean
    )

    fun computeSolubilityResult(session: IonicSession, constants: IonicConstants): KspSolubilityResult {
        val salt = resolveSalt(session)
        val commRaw = session.safeKspCommonConc().trim().replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
        val commM = commRaw * session.kspCommonUnitEnum().toMolarFactor
        val cM = if (session.kspCommonTypeEnum() == CommonIonType.CATION) commM else 0.0
        val cX = if (session.kspCommonTypeEnum() == CommonIonType.ANION) commM else 0.0
        val iBg = session.safeKspBgIonicStrength().trim().replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0

        val solve = solveRealSolubility(salt, cM, cX, iBg, constants)
        val pureIdeal = solveIdealSolubilityM(salt.stoichA, salt.stoichB, 0.0, 0.0, salt.ksp25C)
        val pctChange = if (solve.idealS > 0.0) ((solve.realS - solve.idealS) / solve.idealS) * 100.0 else 0.0

        val effectLabel = when {
            commM > 0.0 && solve.realS < pureIdeal -> "Common-Ion Suppression (vs. pure water) + Salting-In"
            pctChange > 0.5 -> "Diverse-Ion Salting-In Enhancement"
            pctChange < -0.5 -> "Salting-Out / Activity Suppression"
            else -> "Near-Ideal Aqueous Solubility"
        }

        // Curve from I_bg = 0 to 0.5 M (41 points)
        val curve = (0..40).map { idx ->
            val iVal = 0.5 * idx / 40.0
            val pt = solveRealSolubility(salt, cM, cX, iVal, constants, maxIter = 20)
            KspCurvePoint(
                iBgM = iVal,
                realSolubilityM = pt.realS,
                realSolubilityMgL = pt.realS * salt.molarMassGPerMol * 1000.0
            )
        }

        return KspSolubilityResult(
            salt = salt,
            constants = constants,
            idealSolubilityM = solve.idealS,
            idealSolubilityMgL = solve.idealS * salt.molarMassGPerMol * 1000.0,
            realSolubilityM = solve.realS,
            realSolubilityMgL = solve.realS * salt.molarMassGPerMol * 1000.0,
            percentChangeFromIdeal = pctChange,
            totalIonicStrengthM = solve.totalI,
            backgroundIonicStrengthM = iBg,
            commonIonM = commM,
            gammaPlus = solve.gammaPlus,
            gammaMinus = solve.gammaMinus,
            iterations = solve.iterations,
            converged = solve.converged,
            exceedsDaviesRange = solve.totalI > 0.5,
            effectLabel = effectLabel,
            curvePoints = curve
        )
    }

    fun computePrecipitationResult(session: IonicSession, constants: IonicConstants): KspPrecipitationResult {
        val salt = resolveSalt(session)
        val cM = (session.safeKspPrecipCation().trim().replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0) *
            session.kspPrecipCationUnitEnum().toMolarFactor
        val cX = (session.safeKspPrecipAnion().trim().replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0) *
            session.kspPrecipAnionUnitEnum().toMolarFactor
        val iBg = session.safeKspBgIonicStrength().trim().replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0

        val totalI = (iBg + 0.5 * (cM * salt.chargePlus * salt.chargePlus + cX * salt.chargeMinus * salt.chargeMinus))
            .coerceAtLeast(0.0)
        val iForGamma = totalI.coerceAtMost(2.5)
        val gammaPlus = IonicEngine.activityCoefficient(
            ActiveActivityModel.DAVIES, salt.chargePlus, IonicCatalog.DEFAULT_KIELLAND_PM, iForGamma, constants
        ).coerceIn(1e-4, 5.0)
        val gammaMinus = IonicEngine.activityCoefficient(
            ActiveActivityModel.DAVIES, salt.chargeMinus, IonicCatalog.DEFAULT_KIELLAND_PM, iForGamma, constants
        ).coerceIn(1e-4, 5.0)

        val qsp = if (cM > 0.0 && cX > 0.0) {
            cM.pow(salt.stoichA) * cX.pow(salt.stoichB)
        } else 0.0
        val iap = if (cM > 0.0 && cX > 0.0) {
            (gammaPlus * cM).pow(salt.stoichA) * (gammaMinus * cX).pow(salt.stoichB)
        } else 0.0

        val si = if (iap > 0.0 && salt.ksp25C > 0.0) {
            log10(iap) - log10(salt.ksp25C)
        } else Double.NEGATIVE_INFINITY

        val status = when {
            !si.isFinite() || si < -0.02 -> SaturationStatus.UNDERSATURATED
            si > 0.02 -> SaturationStatus.SUPERSATURATED
            else -> SaturationStatus.EQUILIBRIUM
        }

        return KspPrecipitationResult(
            salt = salt,
            constants = constants,
            cationM = cM,
            anionM = cX,
            totalIonicStrengthM = totalI,
            gammaPlus = gammaPlus,
            gammaMinus = gammaMinus,
            qsp = qsp,
            iap = iap,
            saturationIndex = si,
            status = status,
            exceedsDaviesRange = totalI > 0.5
        )
    }

    fun parseScientific(text: String): Double? {
        val normalized = text.trim().replace("×10^", "e").replace("×10", "e").replace(',', '.').replace(" ", "")
        return normalized.toDoubleOrNull()
    }

    fun formatScientific(value: Double, decimals: Int = 2): String {
        if (!value.isFinite()) return "—"
        if (value == 0.0) return "0"
        return if (abs(value) >= 1e-2 && abs(value) < 1e4) {
            String.format(Locale.US, "%.${decimals + 1}f", value)
        } else {
            String.format(Locale.US, "%.${decimals}e", value)
        }
    }

    fun formatSolubilityMgL(mgL: Double): String {
        if (!mgL.isFinite() || mgL < 0.0) return "—"
        return when {
            mgL == 0.0 -> "0 mg/L"
            mgL >= 100.0 -> String.format(Locale.US, "%.1f mg/L", mgL)
            mgL >= 1.0 -> String.format(Locale.US, "%.2f mg/L", mgL)
            mgL >= 0.001 -> String.format(Locale.US, "%.4f mg/L", mgL)
            else -> String.format(Locale.US, "%.2e mg/L", mgL)
        }
    }

    private fun chargeSuperscript(z: Int): String = when (z) {
        1 -> "⁺"
        2 -> "²⁺"
        3 -> "³⁺"
        4 -> "⁴⁺"
        -1 -> "⁻"
        -2 -> "²⁻"
        -3 -> "³⁻"
        -4 -> "⁴⁻"
        else -> ""
    }
}
