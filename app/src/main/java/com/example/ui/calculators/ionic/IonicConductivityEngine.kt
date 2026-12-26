package com.example.ui.calculators.ionic

import java.util.Locale
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sqrt

enum class CondSubMode(val label: String) {
    MOLAR_CELL_CAL("Molar Cond. & Cell Cal"),
    KOHLRAUSCH_FIT("Kohlrausch Multi-Point Fit")
}

enum class CondUnit(val label: String, val toMicroSPerCm: Double) {
    US_CM("µS/cm", 1.0),
    MS_CM("mS/cm", 1000.0)
}

enum class CellCalInputType(val label: String) {
    CONDUCTANCE_US("G (µS)"),
    CONDUCTANCE_MS("G (mS)"),
    RESISTANCE_OHM("R (Ω)")
}

enum class KohlrauschType(val label: String) {
    STRONG("Strong (Kohlrausch: Λm vs √c)"),
    WEAK("Weak (Ostwald: 1/Λm vs c·Λm)")
}

enum class KohlrauschInputMode(val label: String) {
    KAPPA_US("Enter κ (µS/cm)"),
    LAMBDA_M("Enter Λm (S·cm²/mol)")
}

enum class WeakPlotMode(val label: String) {
    CURVED_LAMBDA_SQRT_C("Λm vs √c (Curved)"),
    LINEAR_OSTWALD("1/Λm vs c·Λm (Linear)")
}

data class KclStandard(
    val id: String,
    val label: String,
    val kappa25MicroSPerCm: Double
)

data class LimitingIonConductivity(
    val symbol: String,
    val equivLambda25: Double,
    val chargeAbs: Int
) {
    val molarLambda25: Double get() = equivLambda25 * chargeAbs
}

data class CondElectrolytePreset(
    val id: String,
    val formula: String,
    val name: String,
    val lambdaM0: Double,
    val breakdown: String
)

data class KohlrauschDataPoint(
    val id: String,
    val concMText: String = "",
    val valueText: String = ""
)

data class CellCalResult(
    val standard: KclStandard,
    val tempC: Double,
    val tempCompensatedKappaMicroS: Double,
    val cellConstantCmInv: Double?
)

data class MolarCondResult(
    val rawKappaMicroS: Double,
    val blankKappaMicroS: Double,
    val netKappaMicroS: Double,
    val concM: Double,
    val molarConductivity: Double?,
    val estimatedTdsPpm: Double,
    val lambdaM0: Double?,
    val alphaPercent: Double?,
    val kaM: Double?,
    val pKa: Double?
)

data class KohlrauschParsedPoint(
    val concM: Double,
    val sqrtC: Double,
    val lambdaM: Double,
    val invLambdaM: Double,
    val cTimesLambda: Double
)

data class KohlrauschFitResult(
    val type: KohlrauschType,
    val points: List<KohlrauschParsedPoint>,
    val slope: Double?,
    val intercept: Double?,
    val rSquared: Double?,
    val lambdaM0: Double?,
    val kohlrauschSlopeK: Double?,
    val kaM: Double?,
    val pKa: Double?,
    val errorMessage: String? = null
)

object IonicConductivityCatalog {
    const val CUSTOM_LAMBDA_ID = "custom"

    val kclStandards: List<KclStandard> = listOf(
        KclStandard("kcl_0001", "0.001 M KCl (147 µS/cm)", 147.0),
        KclStandard("kcl_001", "0.01 M KCl (1413 µS/cm)", 1413.0),
        KclStandard("kcl_01", "0.1 M KCl (12.88 mS/cm)", 12880.0)
    )

    // Limiting ionic molar conductivities λ° at 25 °C (S·cm²/mol)
    val limitingIons: List<LimitingIonConductivity> = listOf(
        LimitingIonConductivity("H⁺", 349.6, 1),
        LimitingIonConductivity("OH⁻", 198.0, 1),
        LimitingIonConductivity("Na⁺", 50.1, 1),
        LimitingIonConductivity("K⁺", 73.5, 1),
        LimitingIonConductivity("NH₄⁺", 73.5, 1),
        LimitingIonConductivity("½Ca²⁺", 59.5, 2),
        LimitingIonConductivity("½Mg²⁺", 53.0, 2),
        LimitingIonConductivity("Cl⁻", 76.3, 1),
        LimitingIonConductivity("NO₃⁻", 71.4, 1),
        LimitingIonConductivity("CH₃COO⁻", 40.9, 1),
        LimitingIonConductivity("½SO₄²⁻", 80.0, 2),
        LimitingIonConductivity("HCO₃⁻", 44.5, 1)
    )

    private val ionMap = limitingIons.associateBy { it.symbol }

    private fun lm(symbol: String): Double = ionMap.getValue(symbol).molarLambda25

    val electrolytePresets: List<CondElectrolytePreset> = listOf(
        CondElectrolytePreset("ch3cooh", "CH₃COOH", "Acetic acid (weak)", lm("H⁺") + lm("CH₃COO⁻"), "H⁺ (349.6) + CH₃COO⁻ (40.9)"),
        CondElectrolytePreset("hcl", "HCl", "Hydrochloric acid", lm("H⁺") + lm("Cl⁻"), "H⁺ (349.6) + Cl⁻ (76.3)"),
        CondElectrolytePreset("kcl", "KCl", "Potassium chloride", lm("K⁺") + lm("Cl⁻"), "K⁺ (73.5) + Cl⁻ (76.3)"),
        CondElectrolytePreset("nacl", "NaCl", "Sodium chloride", lm("Na⁺") + lm("Cl⁻"), "Na⁺ (50.1) + Cl⁻ (76.3)"),
        CondElectrolytePreset("naoh", "NaOH", "Sodium hydroxide", lm("Na⁺") + lm("OH⁻"), "Na⁺ (50.1) + OH⁻ (198.0)"),
        CondElectrolytePreset("nh4oh", "NH₄OH", "Ammonia (weak)", lm("NH₄⁺") + lm("OH⁻"), "NH₄⁺ (73.5) + OH⁻ (198.0)"),
        CondElectrolytePreset("kno3", "KNO₃", "Potassium nitrate", lm("K⁺") + lm("NO₃⁻"), "K⁺ (73.5) + NO₃⁻ (71.4)"),
        CondElectrolytePreset("ch3coona", "CH₃COONa", "Sodium acetate", lm("Na⁺") + lm("CH₃COO⁻"), "Na⁺ (50.1) + CH₃COO⁻ (40.9)"),
        CondElectrolytePreset("nahco3", "NaHCO₃", "Sodium bicarbonate", lm("Na⁺") + lm("HCO₃⁻"), "Na⁺ (50.1) + HCO₃⁻ (44.5)"),
        CondElectrolytePreset("cacl2", "CaCl₂", "Calcium chloride", lm("½Ca²⁺") + 2 * lm("Cl⁻"), "Ca²⁺ (119.0) + 2 Cl⁻ (152.6)"),
        CondElectrolytePreset("na2so4", "Na₂SO₄", "Sodium sulfate", 2 * lm("Na⁺") + lm("½SO₄²⁻"), "2 Na⁺ (100.2) + SO₄²⁻ (160.0)"),
        CondElectrolytePreset("mgso4", "MgSO₄", "Magnesium sulfate", lm("½Mg²⁺") + lm("½SO₄²⁻"), "Mg²⁺ (106.0) + SO₄²⁻ (160.0)")
    )

    fun findPreset(id: String?): CondElectrolytePreset? = id?.let { key ->
        electrolytePresets.firstOrNull { it.id == key }
    }

    // Textbook Aqueous KCl (6 pts, 25 °C, dilute Kohlrausch regime) in Λm (S·cm²/mol)
    val sampleStrongKcl: List<KohlrauschDataPoint> = listOf(
        KohlrauschDataPoint("kcl_1", "0.0005", "147.81"),
        KohlrauschDataPoint("kcl_2", "0.001", "146.95"),
        KohlrauschDataPoint("kcl_3", "0.002", "145.75"),
        KohlrauschDataPoint("kcl_4", "0.005", "143.55"),
        KohlrauschDataPoint("kcl_5", "0.010", "141.27"),
        KohlrauschDataPoint("kcl_6", "0.020", "138.34")
    )

    // Textbook Acetic Acid (6 pts, 25 °C, Λm° = 390.5, Ka ≈ 1.75e-5, pKa ≈ 4.76) in Λm (S·cm²/mol)
    val sampleWeakAceticAcid: List<KohlrauschDataPoint> = listOf(
        KohlrauschDataPoint("ha_1", "0.0005", "67.44"),
        KohlrauschDataPoint("ha_2", "0.001", "48.38"),
        KohlrauschDataPoint("ha_3", "0.002", "34.81"),
        KohlrauschDataPoint("ha_4", "0.005", "22.39"),
        KohlrauschDataPoint("ha_5", "0.010", "15.96"),
        KohlrauschDataPoint("ha_6", "0.050", "7.23")
    )
}

object IonicConductivityEngine {

    fun computeCellCalibration(session: IonicSession): CellCalResult {
        val std = IonicConductivityCatalog.kclStandards.firstOrNull { it.id == session.condCalStdId }
            ?: IonicConductivityCatalog.kclStandards[1]
        val tempC = session.safeCondCalTemp().trim().replace(',', '.').toDoubleOrNull() ?: 25.0
        val kappaT = std.kappa25MicroSPerCm * (1.0 + 0.019 * (tempC - 25.0))
        val rawVal = session.safeCondCalReading().trim().replace(',', '.').toDoubleOrNull()
        val kCell = if (rawVal != null && rawVal > 0.0 && rawVal.isFinite()) {
            when (session.condCalInputTypeEnum()) {
                CellCalInputType.CONDUCTANCE_US -> kappaT / rawVal
                CellCalInputType.CONDUCTANCE_MS -> kappaT / (rawVal * 1000.0)
                CellCalInputType.RESISTANCE_OHM -> (kappaT * 1e-6) * rawVal
            }
        } else null

        return CellCalResult(
            standard = std,
            tempC = tempC,
            tempCompensatedKappaMicroS = kappaT,
            cellConstantCmInv = kCell
        )
    }

    fun computeMolarConductivity(session: IonicSession): MolarCondResult {
        val rawKappa = (session.safeCondKappaText().trim().replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0) *
            session.condKappaUnitEnum().toMicroSPerCm
        val blankKappa = session.safeCondBlankText().trim().replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
        val netKappa = (rawKappa - blankKappa).coerceAtLeast(0.0)
        val concM = (session.safeCondConcText().trim().replace(',', '.').toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0) *
            session.condConcUnitEnum().toMolarFactor

        // Λm = 1000 * κ_net(S/cm) / c(mol/L) = (κ_net(µS/cm) * 1e-3) / c(mol/L)
        val lambdaM = if (concM > 0.0) (netKappa * 1e-3) / concM else null
        val tdsPpm = netKappa * 0.5

        val preset = IonicConductivityCatalog.findPreset(session.condElectrolyteId)
        val lambdaM0 = if (session.condElectrolyteId == IonicConductivityCatalog.CUSTOM_LAMBDA_ID) {
            session.safeCondCustomLambda0().trim().replace(',', '.').toDoubleOrNull()?.takeIf { it > 0.0 }
        } else {
            preset?.lambdaM0
        }

        val validWeak = lambdaM != null && lambdaM0 != null && lambdaM > 0.0 && lambdaM < lambdaM0
        val alpha = if (validWeak) lambdaM!! / lambdaM0!! else null
        val ka = if (alpha != null && concM > 0.0 && alpha < 1.0) {
            (concM * alpha * alpha) / (1.0 - alpha)
        } else null
        val pKa = if (ka != null && ka > 0.0 && ka.isFinite()) -log10(ka) else null

        return MolarCondResult(
            rawKappaMicroS = rawKappa,
            blankKappaMicroS = blankKappa,
            netKappaMicroS = netKappa,
            concM = concM,
            molarConductivity = lambdaM,
            estimatedTdsPpm = tdsPpm,
            lambdaM0 = lambdaM0,
            alphaPercent = alpha?.times(100.0),
            kaM = ka,
            pKa = pKa
        )
    }

    fun fitKohlrausch(session: IonicSession): KohlrauschFitResult {
        val type = session.condKohlrauschTypeEnum()
        val inputMode = session.condKohlrauschInputModeEnum()
        val parsed = session.safeCondKohlrauschRows().mapNotNull { row ->
            val c = row.concMText.trim().replace(',', '.').toDoubleOrNull() ?: return@mapNotNull null
            val v = row.valueText.trim().replace(',', '.').toDoubleOrNull() ?: return@mapNotNull null
            if (c <= 0.0 || v <= 0.0 || !c.isFinite() || !v.isFinite()) return@mapNotNull null
            val lambdaM = when (inputMode) {
                KohlrauschInputMode.KAPPA_US -> (v * 1e-3) / c
                KohlrauschInputMode.LAMBDA_M -> v
            }
            if (lambdaM <= 0.0 || !lambdaM.isFinite()) return@mapNotNull null
            KohlrauschParsedPoint(
                concM = c,
                sqrtC = sqrt(c),
                lambdaM = lambdaM,
                invLambdaM = 1.0 / lambdaM,
                cTimesLambda = c * lambdaM
            )
        }.sortedBy { it.concM }

        if (parsed.size < 2) {
            return KohlrauschFitResult(
                type = type,
                points = parsed,
                slope = null,
                intercept = null,
                rSquared = null,
                lambdaM0 = null,
                kohlrauschSlopeK = null,
                kaM = null,
                pKa = null,
                errorMessage = "Enter at least 2 valid data points (c > 0 and κ/Λm > 0)."
            )
        }

        val xs = when (type) {
            KohlrauschType.STRONG -> parsed.map { it.sqrtC }
            KohlrauschType.WEAK -> parsed.map { it.cTimesLambda }
        }
        val ys = when (type) {
            KohlrauschType.STRONG -> parsed.map { it.lambdaM }
            KohlrauschType.WEAK -> parsed.map { it.invLambdaM }
        }

        val ols = linearOls(xs, ys) ?: return KohlrauschFitResult(
            type = type,
            points = parsed,
            slope = null,
            intercept = null,
            rSquared = null,
            lambdaM0 = null,
            kohlrauschSlopeK = null,
            kaM = null,
            pKa = null,
            errorMessage = "Concentration values must vary to perform regression."
        )

        return when (type) {
            KohlrauschType.STRONG -> KohlrauschFitResult(
                type = type,
                points = parsed,
                slope = ols.slope,
                intercept = ols.intercept,
                rSquared = ols.rSquared,
                lambdaM0 = ols.intercept,
                kohlrauschSlopeK = -ols.slope,
                kaM = null,
                pKa = null
            )
            KohlrauschType.WEAK -> {
                val lm0 = if (ols.intercept > 0.0) 1.0 / ols.intercept else null
                val ka = if (ols.intercept > 0.0 && ols.slope > 0.0) {
                    (ols.intercept * ols.intercept) / ols.slope
                } else null
                val pKa = if (ka != null && ka > 0.0 && ka.isFinite()) -log10(ka) else null
                KohlrauschFitResult(
                    type = type,
                    points = parsed,
                    slope = ols.slope,
                    intercept = ols.intercept,
                    rSquared = ols.rSquared,
                    lambdaM0 = lm0,
                    kohlrauschSlopeK = null,
                    kaM = ka,
                    pKa = pKa
                )
            }
        }
    }

    private data class OlsResult(val slope: Double, val intercept: Double, val rSquared: Double)

    private fun linearOls(xs: List<Double>, ys: List<Double>): OlsResult? {
        val n = xs.size
        if (n < 2) return null
        val xMean = xs.average()
        val yMean = ys.average()
        var sxx = 0.0
        var sxy = 0.0
        var syy = 0.0
        for (i in 0 until n) {
            val dx = xs[i] - xMean
            val dy = ys[i] - yMean
            sxx += dx * dx
            sxy += dx * dy
            syy += dy * dy
        }
        if (sxx <= 1e-30) return null
        val slope = sxy / sxx
        val intercept = yMean - slope * xMean
        val r2 = if (syy > 1e-30) {
            var ssRes = 0.0
            for (i in 0 until n) {
                val err = ys[i] - (slope * xs[i] + intercept)
                ssRes += err * err
            }
            (1.0 - ssRes / syy).coerceIn(0.0, 1.0)
        } else 1.0
        return OlsResult(slope, intercept, r2)
    }

    fun parseCsvRows(csv: String): List<KohlrauschDataPoint> {
        val out = mutableListOf<KohlrauschDataPoint>()
        csv.lineSequence().forEachIndexed { idx, rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty()) return@forEachIndexed
            val parts = line.split(',', ';', '\t').map { it.trim() }
            if (parts.size < 2) return@forEachIndexed
            val c = parts[0].toDoubleOrNull()
            val v = parts[1].toDoubleOrNull()
            if (c != null && v != null && c > 0.0 && v > 0.0) {
                out += KohlrauschDataPoint("csv_${idx}_${System.nanoTime() % 10000}", parts[0], parts[1])
            }
        }
        return out
    }

    fun buildShareReport(uiState: IonicUiState): String {
        val sb = StringBuilder()
        val s = uiState.session
        val tab = s.activeTabEnum()
        sb.appendLine("Ionic Strength & Conductivity Report")
        sb.appendLine("Active Tab: ${tab.title}")
        sb.appendLine("----------------------------------------")

        when (tab) {
            IonicTab.IONIC_STRENGTH -> {
                val r = uiState.result
                sb.appendLine("Temperature: ${IonicEngine.formatNumber(r.constants.tempC, 1)} °C (${IonicEngine.formatNumber(r.constants.tempK, 2)} K)")
                sb.appendLine("Water εᵣ: ${IonicEngine.formatNumber(r.constants.dielectricConstant, 2)} | A: ${IonicEngine.formatNumber(r.constants.debyeA, 4)} | B: ${IonicEngine.formatNumber(r.constants.debyeBNm, 3)} nm⁻¹·M⁻¹/²")
                sb.appendLine("Model: ${r.activeModel.fullName}")
                sb.appendLine("Ionic Strength I: ${IonicEngine.formatIonicStrengthM(r.ionicStrengthM)} M (${IonicEngine.formatNumber(r.ionicStrengthMm, 2)} mM)")
                r.debyeLengthNm?.let { sb.appendLine("Debye Length κ⁻¹: ${IonicEngine.formatNumber(it, 3)} nm") }
                sb.appendLine("Mean γ±: ${r.meanGammaLabel} (${r.meanGammaSubtitle})")
                sb.appendLine()
                sb.appendLine("Ion,Charge,Molarity (M),Gamma,Activity (M)")
                r.ions.forEach { ion ->
                    sb.appendLine("${ion.symbol},${ion.charge},${String.format(Locale.US, "%.6g", ion.molarityM)},${IonicEngine.formatNumber(ion.gamma, 4)},${String.format(Locale.US, "%.6g", ion.activityM)}")
                }
            }

            IonicTab.SOLUBILITY_KSP -> {
                val mode = s.kspSubModeEnum()
                sb.appendLine("Mode: ${mode.label}")
                if (mode == KspSubMode.SOLUBILITY) {
                    val r = uiState.kspSolubilityResult
                    sb.appendLine("Salt: ${r.salt.formula} (${r.salt.name}) | Ksp = ${IonicKspEngine.formatScientific(r.salt.ksp25C, 2)} | Mw = ${IonicEngine.formatNumber(r.salt.molarMassGPerMol, 2)} g/mol")
                    sb.appendLine("Background I_bg: ${IonicEngine.formatIonicStrengthM(r.backgroundIonicStrengthM)} M | Total I: ${IonicEngine.formatIonicStrengthM(r.totalIonicStrengthM)} M")
                    sb.appendLine("Ideal Solubility: ${IonicKspEngine.formatScientific(r.idealSolubilityM, 3)} mol/L (${IonicKspEngine.formatSolubilityMgL(r.idealSolubilityMgL)})")
                    sb.appendLine("Real Solubility (Davies): ${IonicKspEngine.formatScientific(r.realSolubilityM, 3)} mol/L (${IonicKspEngine.formatSolubilityMgL(r.realSolubilityMgL)})")
                    sb.appendLine("Change vs Ideal: ${String.format(Locale.US, "%+.2f", r.percentChangeFromIdeal)}% (${r.effectLabel})")
                    sb.appendLine("γ+ = ${IonicEngine.formatNumber(r.gammaPlus, 4)} | γ- = ${IonicEngine.formatNumber(r.gammaMinus, 4)}")
                } else {
                    val r = uiState.kspPrecipitationResult
                    sb.appendLine("Salt: ${r.salt.formula} | Ksp = ${IonicKspEngine.formatScientific(r.salt.ksp25C, 2)}")
                    sb.appendLine("[${r.salt.cationSymbol}] = ${IonicKspEngine.formatScientific(r.cationM, 3)} M | [${r.salt.anionSymbol}] = ${IonicKspEngine.formatScientific(r.anionM, 3)} M")
                    sb.appendLine("Total I = ${IonicEngine.formatIonicStrengthM(r.totalIonicStrengthM)} M | γ+ = ${IonicEngine.formatNumber(r.gammaPlus, 4)} | γ- = ${IonicEngine.formatNumber(r.gammaMinus, 4)}")
                    sb.appendLine("Qsp = ${IonicKspEngine.formatScientific(r.qsp, 3)}")
                    sb.appendLine("IAP = ${IonicKspEngine.formatScientific(r.iap, 3)}")
                    sb.appendLine("SI = log10(IAP/Ksp) = ${if (r.saturationIndex.isFinite()) IonicEngine.formatNumber(r.saturationIndex, 3) else "—"}")
                    sb.appendLine("Status: ${r.status.headline} — ${r.status.detail}")
                }
            }

            IonicTab.CONDUCTIVITY -> {
                val mode = s.condSubModeEnum()
                sb.appendLine("Mode: ${mode.label}")
                if (mode == CondSubMode.MOLAR_CELL_CAL) {
                    val r = uiState.molarCondResult
                    val cal = uiState.cellCalResult
                    cal.cellConstantCmInv?.let {
                        sb.appendLine("Cell Constant K_cell: ${IonicEngine.formatNumber(it, 4)} cm⁻¹ (${cal.standard.label} @ ${IonicEngine.formatNumber(cal.tempC, 1)} °C)")
                    }
                    sb.appendLine("κ_raw: ${IonicEngine.formatNumber(r.rawKappaMicroS, 2)} µS/cm | Blank κ₀: ${IonicEngine.formatNumber(r.blankKappaMicroS, 2)} µS/cm | κ_net: ${IonicEngine.formatNumber(r.netKappaMicroS, 2)} µS/cm")
                    sb.appendLine("Concentration c: ${IonicKspEngine.formatScientific(r.concM, 4)} M")
                    r.molarConductivity?.let { sb.appendLine("Molar Conductivity Λm: ${IonicEngine.formatNumber(it, 2)} S·cm²/mol") }
                    sb.appendLine("Est. TDS: ${IonicEngine.formatNumber(r.estimatedTdsPpm, 1)} ppm")
                    r.lambdaM0?.let { sb.appendLine("Λm°: ${IonicEngine.formatNumber(it, 2)} S·cm²/mol") }
                    r.alphaPercent?.let { sb.appendLine("Degree of Dissociation α: ${IonicEngine.formatNumber(it, 2)}%") }
                    r.kaM?.let { sb.appendLine("Ostwald Ka: ${IonicKspEngine.formatScientific(it, 3)} M") }
                    r.pKa?.let { sb.appendLine("pKa: ${IonicEngine.formatNumber(it, 3)}") }
                } else {
                    val fit = uiState.kohlrauschFitResult
                    sb.appendLine("Model: ${fit.type.label}")
                    fit.lambdaM0?.let { sb.appendLine("Λm°: ${IonicEngine.formatNumber(it, 2)} S·cm²/mol") }
                    fit.kohlrauschSlopeK?.let { sb.appendLine("Kohlrausch Slope K: ${IonicEngine.formatNumber(it, 2)} S·cm²·mol⁻³/²·L¹/²") }
                    fit.kaM?.let { sb.appendLine("Ostwald Ka: ${IonicKspEngine.formatScientific(it, 3)} M") }
                    fit.pKa?.let { sb.appendLine("pKa: ${IonicEngine.formatNumber(it, 3)}") }
                    fit.rSquared?.let { sb.appendLine("R²: ${IonicEngine.formatNumber(it, 5)}") }
                    sb.appendLine()
                    sb.appendLine("CSV Data (c_M,sqrt_c,Lambda_m,1/Lambda_m,c*Lambda_m)")
                    fit.points.forEach { p ->
                        sb.appendLine(
                            "${String.format(Locale.US, "%.6g", p.concM)}," +
                                "${IonicEngine.formatNumber(p.sqrtC, 5)}," +
                                "${IonicEngine.formatNumber(p.lambdaM, 3)}," +
                                "${String.format(Locale.US, "%.6g", p.invLambdaM)}," +
                                "${String.format(Locale.US, "%.6g", p.cTimesLambda)}"
                        )
                    }
                }
            }
        }
        return sb.toString().trimEnd()
    }
}
