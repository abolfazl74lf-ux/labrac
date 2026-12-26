package com.example.ui.calculators.physical.realgas

import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

const val REAL_GAS_R_BAR_L = 0.08314462618 // bar·L / (mol·K)
const val REAL_GAS_R_JOULE = 8.314462618   // J / (mol·K)

enum class VdwSolveMode(val label: String) {
    PRESSURE("Calculate Pressure (P)"),
    MOLES("Cylinder / Vessel Moles (n)")
}

enum class GasTempUnit(val label: String) {
    CELSIUS("°C"),
    KELVIN("K");

    fun toKelvin(value: Double): Double = when (this) {
        CELSIUS -> value + 273.15
        KELVIN -> value
    }

    fun fromKelvin(kelvin: Double): Double = when (this) {
        CELSIUS -> kelvin - 273.15
        KELVIN -> kelvin
    }
}

enum class GasVolumeUnit(val label: String, val toLitersFactor: Double) {
    LITERS("L", 1.0),
    MILLILITERS("mL", 1e-3);

    fun toLiters(value: Double): Double = value * toLitersFactor
    fun fromLiters(liters: Double): Double = liters / toLitersFactor
}

enum class GasPressureUnit(val label: String, val toBarFactor: Double) {
    BAR("bar", 1.0),
    ATM("atm", 1.01325),
    PSI("psi", 0.06894757293168361),
    KPA("kPa", 0.01);

    fun toBar(value: Double): Double = value * toBarFactor
    fun fromBar(bar: Double): Double = bar / toBarFactor
}

enum class GasPhaseBadge(val label: String) {
    SUPERCRITICAL("Supercritical Fluid"),
    COMPRESSED_GAS("Compressed Gas"),
    NEAR_IDEAL("Near-Ideal Gas"),
    SUBCRITICAL_HIGH_P("High-P / Near-Condensation")
}

data class VanDerWaalsGas(
    val id: String,
    val name: String,
    val formula: String,
    val a: Double,          // bar·L²/mol²
    val b: Double,          // L/mol
    val molarMass: Double,  // g/mol
    val tcK: Double,        // Critical temperature (K)
    val pcBar: Double,      // Critical pressure (bar)
    val isCustom: Boolean = false
)

val COMMON_VDW_GASES = listOf(
    VanDerWaalsGas("co2", "Carbon Dioxide", "CO₂", 3.658, 0.0429, 44.010, 304.13, 73.77),
    VanDerWaalsGas("n2", "Nitrogen", "N₂", 1.370, 0.0387, 28.013, 126.19, 33.96),
    VanDerWaalsGas("o2", "Oxygen", "O₂", 1.382, 0.0319, 31.998, 154.58, 50.43),
    VanDerWaalsGas("he", "Helium", "He", 0.0346, 0.0237, 4.003, 5.195, 2.275),
    VanDerWaalsGas("h2", "Hydrogen", "H₂", 0.2476, 0.0266, 2.016, 33.15, 12.96),
    VanDerWaalsGas("ar", "Argon", "Ar", 1.355, 0.0320, 39.948, 150.69, 48.63),
    VanDerWaalsGas("ch4", "Methane", "CH₄", 2.303, 0.0431, 16.043, 190.56, 45.99),
    VanDerWaalsGas("nh3", "Ammonia", "NH₃", 4.225, 0.0371, 17.031, 405.40, 113.33),
    VanDerWaalsGas("h2o", "Water Vapor", "H₂O (Vapor)", 5.536, 0.0305, 18.015, 647.10, 220.64),
    VanDerWaalsGas("cl2", "Chlorine", "Cl₂", 6.579, 0.0562, 70.906, 416.90, 79.91),
    VanDerWaalsGas("custom", "Custom", "Custom", 3.658, 0.0429, 0.0, 0.0, 0.0, isCustom = true)
)

data class VdwResult(
    val mode: VdwSolveMode,
    val a: Double,
    val b: Double,
    val nMol: Double,
    val vLiters: Double,
    val tKelvin: Double,
    val pRealBar: Double,
    val pIdealBar: Double,
    val nIdealMol: Double,
    val gasMassGrams: Double?,
    val kineticTermBar: Double,
    val attractionTermBar: Double,
    val percentDeviation: Double,
    val compressibilityZ: Double,
    val phaseBadge: GasPhaseBadge,
    val phaseNote: String,
    val multipleRootsWarning: Boolean = false,
    val stepByStepMath: String
)

object RealGasesEngine {

    fun parseDouble(raw: String): Double? {
        val cleaned = raw.trim().replace(',', '.')
        if (cleaned.isEmpty()) return null
        return cleaned.toDoubleOrNull()?.takeIf { it.isFinite() }
    }

    fun formatFixed(value: Double, decimals: Int = 3): String {
        if (!value.isFinite()) return "—"
        return String.format(Locale.US, "%.${decimals}f", value)
    }

    fun pressureAtVolumeBar(n: Double, vL: Double, tK: Double, a: Double, b: Double): Double? {
        val freeVol = vL - n * b
        if (freeVol <= 0.0 || vL <= 0.0) return null
        val p = (n * REAL_GAS_R_BAR_L * tK) / freeVol - (a * n * n) / (vL * vL)
        return p.takeIf { it.isFinite() }
    }

    fun idealPressureAtVolumeBar(n: Double, vL: Double, tK: Double): Double =
        (n * REAL_GAS_R_BAR_L * tK) / vL

    fun classifyPhase(
        gas: VanDerWaalsGas?,
        tK: Double,
        pBar: Double,
        z: Double
    ): Pair<GasPhaseBadge, String> {
        if (gas != null && !gas.isCustom && gas.tcK > 0.0 && gas.pcBar > 0.0) {
            if (tK > gas.tcK && pBar > gas.pcBar) {
                return GasPhaseBadge.SUPERCRITICAL to
                    "T > Tc (${formatFixed(gas.tcK, 1)} K) & P > Pc (${formatFixed(gas.pcBar, 1)} bar)"
            }
            if (tK < gas.tcK && pBar >= 0.8 * gas.pcBar) {
                return GasPhaseBadge.SUBCRITICAL_HIGH_P to
                    "Below Tc (${formatFixed(gas.tcK, 1)} K) at high pressure — check condensation risk"
            }
        }
        return if (abs(z - 1.0) < 0.025) {
            GasPhaseBadge.NEAR_IDEAL to "Z ≈ 1.00 — ideal gas law is accurate within ~2.5%"
        } else {
            val dominant = if (z < 1.0) "attractions dominate (Z < 1)" else "repulsion/volume dominates (Z > 1)"
            GasPhaseBadge.COMPRESSED_GAS to "Non-ideal gas behavior: $dominant"
        }
    }

    fun solvePressure(
        gas: VanDerWaalsGas?,
        a: Double,
        b: Double,
        nMol: Double,
        vLiters: Double,
        tKelvin: Double
    ): Pair<VdwResult?, String?> {
        if (!a.isFinite() || !b.isFinite() || !nMol.isFinite() || !vLiters.isFinite() || !tKelvin.isFinite()) {
            return null to "Enter valid numeric values."
        }
        if (a < 0.0 || b < 0.0 || nMol <= 0.0 || vLiters <= 0.0 || tKelvin <= 0.0) {
            return null to "Enter positive n, V, T (> 0 K) and non-negative a, b."
        }
        val nb = nMol * b
        if (vLiters <= nb) {
            return null to "Invalid: V (${formatFixed(vLiters, 4)} L) must exceed excluded volume n·b (${formatFixed(nb, 4)} L)."
        }

        val kineticTerm = (nMol * REAL_GAS_R_BAR_L * tKelvin) / (vLiters - nb)
        val attractionTerm = (a * nMol * nMol) / (vLiters * vLiters)
        val pReal = kineticTerm - attractionTerm
        val pIdeal = idealPressureAtVolumeBar(nMol, vLiters, tKelvin)
        val nIdeal = (pReal * vLiters) / (REAL_GAS_R_BAR_L * tKelvin)
        val devPct = ((pReal - pIdeal) / pIdeal) * 100.0
        val z = (pReal * vLiters) / (nMol * REAL_GAS_R_BAR_L * tKelvin)
        val massG = gas?.takeIf { !it.isCustom && it.molarMass > 0.0 }?.let { nMol * it.molarMass }
        val (badge, phaseNote) = classifyPhase(gas, tKelvin, pReal, z)

        val math = buildString {
            appendLine("[P + a(n/V)²](V − n·b) = n·R·T")
            appendLine("R = 0.083145 bar·L/(mol·K), T = ${formatFixed(tKelvin, 2)} K")
            appendLine("Free volume (V − n·b) = ${formatFixed(vLiters, 4)} − ${formatFixed(nb, 4)} = ${formatFixed(vLiters - nb, 4)} L")
            appendLine("Kinetic term nRT/(V − n·b) = ${formatFixed(kineticTerm, 3)} bar")
            appendLine("Attraction term a(n/V)² = ${formatFixed(attractionTerm, 3)} bar")
            appendLine("Real P_vdW = ${formatFixed(pReal, 3)} bar (${formatFixed(GasPressureUnit.ATM.fromBar(pReal), 3)} atm)")
            appendLine("Ideal P = nRT/V = ${formatFixed(pIdeal, 3)} bar | Dev = ${String.format(Locale.US, "%+.2f", devPct)}%")
            append("Z = PV/(nRT) = ${formatFixed(z, 4)}")
        }

        return VdwResult(
            mode = VdwSolveMode.PRESSURE,
            a = a,
            b = b,
            nMol = nMol,
            vLiters = vLiters,
            tKelvin = tKelvin,
            pRealBar = pReal,
            pIdealBar = pIdeal,
            nIdealMol = nIdeal,
            gasMassGrams = massG,
            kineticTermBar = kineticTerm,
            attractionTermBar = attractionTerm,
            percentDeviation = devPct,
            compressibilityZ = z,
            phaseBadge = badge,
            phaseNote = phaseNote,
            stepByStepMath = math
        ) to null
    }

    /**
     * Solves P_vdW(n) = P_meas numerically for real moles n inside (0, V/b).
     * When subcritical Van der Waals loops produce >1 root, selects the vapor/gas root
     * (lowest positive n) and flags multipleRootsWarning = true.
     */
    fun solveMoles(
        gas: VanDerWaalsGas?,
        a: Double,
        b: Double,
        pMeasBar: Double,
        vLiters: Double,
        tKelvin: Double
    ): Pair<VdwResult?, String?> {
        if (!a.isFinite() || !b.isFinite() || !pMeasBar.isFinite() || !vLiters.isFinite() || !tKelvin.isFinite()) {
            return null to "Enter valid numeric values."
        }
        if (a < 0.0 || b < 0.0 || pMeasBar <= 0.0 || vLiters <= 0.0 || tKelvin <= 0.0) {
            return null to "Enter positive P, V, T (> 0 K) and non-negative a, b."
        }

        val nIdeal = (pMeasBar * vLiters) / (REAL_GAS_R_BAR_L * tKelvin)
        val roots = findPositiveMolesRoots(a, b, pMeasBar, vLiters, tKelvin)
        if (roots.isEmpty()) {
            return null to "No physical real-gas solution found for these P, V, T conditions."
        }

        val nReal = roots.first()
        val multipleRoots = roots.size > 1
        val nb = nReal * b
        if (vLiters <= nb) {
            return null to "Solved moles violate V > n·b excluded volume bound."
        }

        val kineticTerm = (nReal * REAL_GAS_R_BAR_L * tKelvin) / (vLiters - nb)
        val attractionTerm = (a * nReal * nReal) / (vLiters * vLiters)
        val pIdeal = idealPressureAtVolumeBar(nReal, vLiters, tKelvin)
        val devPct = ((pMeasBar - pIdeal) / pIdeal) * 100.0
        val z = (pMeasBar * vLiters) / (nReal * REAL_GAS_R_BAR_L * tKelvin)
        val massG = gas?.takeIf { !it.isCustom && it.molarMass > 0.0 }?.let { nReal * it.molarMass }
        val (badge, phaseNote) = classifyPhase(gas, tKelvin, pMeasBar, z)

        val math = buildString {
            appendLine("Solving cubic: (ab/V²)n³ − (a/V)n² + (RT + Pb)n − PV = 0")
            appendLine("P = ${formatFixed(pMeasBar, 3)} bar, V = ${formatFixed(vLiters, 4)} L, T = ${formatFixed(tKelvin, 2)} K")
            appendLine("Ideal estimate n_ideal = PV/(RT) = ${formatFixed(nIdeal, 4)} mol")
            appendLine("Real Van der Waals n = ${formatFixed(nReal, 4)} mol (${String.format(Locale.US, "%+.2f", ((nReal - nIdeal) / nIdeal) * 100.0)}% vs ideal)")
            massG?.let { appendLine("Estimated Gas Mass = n × ${formatFixed(gas!!.molarMass, 2)} g/mol = ${formatFixed(it, 2)} g") }
            appendLine("Excluded volume n·b = ${formatFixed(nb, 4)} L (${formatFixed((nb / vLiters) * 100.0, 1)}% of vessel V)")
            append("Z = PV/(n_real·RT) = ${formatFixed(z, 4)}")
        }

        return VdwResult(
            mode = VdwSolveMode.MOLES,
            a = a,
            b = b,
            nMol = nReal,
            vLiters = vLiters,
            tKelvin = tKelvin,
            pRealBar = pMeasBar,
            pIdealBar = pIdeal,
            nIdealMol = nIdeal,
            gasMassGrams = massG,
            kineticTermBar = kineticTerm,
            attractionTermBar = attractionTerm,
            percentDeviation = devPct,
            compressibilityZ = z,
            phaseBadge = badge,
            phaseNote = phaseNote,
            multipleRootsWarning = multipleRoots,
            stepByStepMath = math
        ) to null
    }

    private fun findPositiveMolesRoots(
        a: Double,
        b: Double,
        pBar: Double,
        vL: Double,
        tK: Double
    ): List<Double> {
        // f(n) = (a*b/V^2) n^3 - (a/V) n^2 + (RT + P*b) n - P*V = 0
        if (b == 0.0) {
            if (a == 0.0) {
                return listOf((pBar * vL) / (REAL_GAS_R_BAR_L * tK))
            }
            // Quadratic: -(a/V) n^2 + RT n - PV = 0  => (a/V) n^2 - RT n + PV = 0
            val qa = a / vL
            val qb = -REAL_GAS_R_BAR_L * tK
            val qc = pBar * vL
            val disc = qb * qb - 4.0 * qa * qc
            if (disc < 0.0) return emptyList()
            val sq = sqrt(disc)
            return listOf((-qb - sq) / (2.0 * qa), (-qb + sq) / (2.0 * qa)).filter { it > 0.0 }
        }

        val maxN = (vL / b) * (1.0 - 1e-7)
        fun g(n: Double): Double =
            (n * REAL_GAS_R_BAR_L * tK) / (vL - n * b) - (a * n * n) / (vL * vL) - pBar

        // Build dense hybrid sample grid in (0, maxN) to catch all sign changes reliably
        val samples = ArrayList<Double>(260)
        val loEps = min(1e-8, maxN * 1e-7)
        for (i in 0..100) {
            val frac = i / 100.0
            samples.add(loEps + frac * (maxN * 0.25 - loEps))
        }
        for (i in 1..100) {
            val frac = i / 100.0
            samples.add(maxN * 0.25 + frac * (maxN * 0.70))
        }
        for (i in 1..50) {
            val frac = i / 50.0
            samples.add(maxN * 0.95 + frac * (maxN * 0.05))
        }

        val roots = mutableListOf<Double>()
        var prevN = samples.first()
        var prevG = g(prevN)
        for (i in 1 until samples.size) {
            val curN = samples[i]
            val curG = g(curN)
            if (prevG == 0.0) {
                roots.add(prevN)
            } else if ((prevG < 0.0 && curG > 0.0) || (prevG > 0.0 && curG < 0.0)) {
                roots.add(bisect(::g, prevN, curN))
            }
            prevN = curN
            prevG = curG
        }

        // Fallback if very close to maxN pole
        if (roots.isEmpty()) {
            val highN = (vL / b) * (1.0 - 1e-11)
            val gLo = g(loEps)
            val gHi = g(highN)
            if (gLo < 0.0 && gHi > 0.0) {
                roots.add(bisect(::g, loEps, highN))
            }
        }

        // Deduplicate near-identical roots
        val distinct = mutableListOf<Double>()
        roots.sorted().forEach { r ->
            if (distinct.isEmpty() || abs(r - distinct.last()) > max(1e-6, r * 1e-5)) {
                distinct.add(r)
            }
        }
        return distinct
    }

    private fun bisect(fn: (Double) -> Double, lowStart: Double, highStart: Double): Double {
        var lo = lowStart
        var hi = highStart
        var fLo = fn(lo)
        repeat(64) {
            val mid = 0.5 * (lo + hi)
            val fMid = fn(mid)
            if (abs(fMid) < 1e-12 || abs(hi - lo) < 1e-12 * max(1.0, abs(mid))) {
                return mid
            }
            if ((fLo < 0.0 && fMid < 0.0) || (fLo > 0.0 && fMid > 0.0)) {
                lo = mid
                fLo = fMid
            } else {
                hi = mid
            }
        }
        return 0.5 * (lo + hi)
    }
}
