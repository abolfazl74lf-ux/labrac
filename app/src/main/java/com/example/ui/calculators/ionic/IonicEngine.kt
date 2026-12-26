package com.example.ui.calculators.ionic

import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sqrt

object IonicEngine {

    /**
     * Malmberg–Maryott (1956) polynomial for the static dielectric constant of pure water
     * between 0 °C and 100 °C. Yields 78.30 at 25.0 °C.
     */
    fun waterDielectricConstant(tempC: Double): Double {
        val t = tempC.coerceIn(0.0, 100.0)
        return 87.740 - 0.40008 * t + 9.398e-4 * t * t - 1.410e-6 * t * t * t
    }

    /**
     * Computes temperature-aware Debye–Hückel constants A(T) and B(T) for aqueous solutions.
     * - A(T) in M^(-1/2)
     * - B(T) in nm^(-1) M^(-1/2) (and pm^(-1) M^(-1/2))
     */
    fun computeConstants(tempValue: Double, unit: TempUnit): IonicConstants {
        val tempC = when (unit) {
            TempUnit.CELSIUS -> tempValue
            TempUnit.KELVIN -> tempValue - 273.15
        }
        val clampedC = tempC.coerceIn(0.0, 100.0)
        val tempK = clampedC + 273.15
        val eps = waterDielectricConstant(clampedC)
        val epsT = eps * tempK
        val debyeA = 1.82483e6 / epsT.pow(1.5)
        // 50.2916 gives Å^(-1) M^(-1/2); multiplying by 10 converts to nm^(-1) M^(-1/2)
        val debyeBNm = (50.2916 / sqrt(epsT)) * 10.0
        val debyeBPm = debyeBNm / 1000.0
        return IonicConstants(
            tempC = clampedC,
            tempK = tempK,
            dielectricConstant = eps,
            debyeA = debyeA,
            debyeBNm = debyeBNm,
            debyeBPm = debyeBPm,
            tempOutOfRange = tempC < 0.0 || tempC > 100.0
        )
    }

    fun selectActiveModel(mode: ActivityModelMode, ionicStrengthM: Double): ActiveActivityModel =
        when (mode) {
            ActivityModelMode.AUTO -> when {
                ionicStrengthM <= 0.005 -> ActiveActivityModel.LIMITING_LAW
                ionicStrengthM <= 0.1 -> ActiveActivityModel.EXTENDED_DH
                else -> ActiveActivityModel.DAVIES
            }
            ActivityModelMode.LIMITING_LAW -> ActiveActivityModel.LIMITING_LAW
            ActivityModelMode.EXTENDED_DH -> ActiveActivityModel.EXTENDED_DH
            ActivityModelMode.DAVIES -> ActiveActivityModel.DAVIES
        }

    fun activityCoefficient(
        model: ActiveActivityModel,
        charge: Int,
        kiellandPm: Double,
        ionicStrengthM: Double,
        constants: IonicConstants
    ): Double {
        if (ionicStrengthM <= 0.0 || charge == 0) return 1.0
        val sqrtI = sqrt(ionicStrengthM)
        val zSq = (charge * charge).toDouble()
        val a0 = if (kiellandPm > 0.0) kiellandPm else IonicCatalog.DEFAULT_KIELLAND_PM
        val logGamma = when (model) {
            ActiveActivityModel.LIMITING_LAW ->
                -constants.debyeA * zSq * sqrtI
            ActiveActivityModel.EXTENDED_DH ->
                -(constants.debyeA * zSq * sqrtI) / (1.0 + constants.debyeBPm * a0 * sqrtI)
            ActiveActivityModel.DAVIES ->
                -constants.debyeA * zSq * ((sqrtI / (1.0 + sqrtI)) - 0.3 * ionicStrengthM)
        }
        val gamma = 10.0.pow(logGamma.coerceIn(-12.0, 4.0))
        return if (gamma.isFinite()) gamma else Double.NaN
    }

    fun debyeLengthNm(ionicStrengthM: Double, constants: IonicConstants): Double? {
        if (ionicStrengthM <= 0.0 || !ionicStrengthM.isFinite()) return null
        val kappaNm = constants.debyeBNm * sqrt(ionicStrengthM)
        return if (kappaNm > 0.0 && kappaNm.isFinite()) 1.0 / kappaNm else null
    }

    private data class AggregatedIon(
        val symbol: String,
        val charge: Int,
        var kiellandPm: Double,
        var molarityM: Double,
        var isCustom: Boolean
    )

    fun calculate(
        entries: List<SolutionEntry>,
        temperatureText: String,
        tempUnit: TempUnit,
        modelMode: ActivityModelMode
    ): IonicCalculationResult {
        val parsedTemp = temperatureText.trim().replace(',', '.').toDoubleOrNull()
            ?: if (tempUnit == TempUnit.CELSIUS) 25.0 else 298.15
        val constants = computeConstants(parsedTemp, tempUnit)

        val ionMap = linkedMapOf<String, AggregatedIon>()
        val validSaltEntries = mutableListOf<Pair<ElectrolyteDefinition, Double>>()

        for (entry in entries) {
            val rawConc = entry.concentrationText.trim().replace(',', '.').toDoubleOrNull() ?: continue
            if (rawConc <= 0.0 || !rawConc.isFinite()) continue
            val concM = rawConc * entry.unitEnum().toMolarFactor

            if (entry.isCustomIon) {
                val symbol = entry.customSymbol.trim().ifEmpty { "X" }
                val charge = entry.customCharge.coerceIn(-4, 4)
                val a0 = entry.customKiellandPm.trim().replace(',', '.').toDoubleOrNull()
                    ?.takeIf { it > 0.0 && it.isFinite() }
                    ?: IonicCatalog.DEFAULT_KIELLAND_PM
                val key = "custom|$symbol|$charge"
                val existing = ionMap[key]
                if (existing == null) {
                    ionMap[key] = AggregatedIon(symbol, charge, a0, concM, isCustom = true)
                } else {
                    existing.molarityM += concM
                    existing.kiellandPm = a0
                }
            } else {
                val salt = IonicCatalog.findElectrolyte(entry.electrolyteId) ?: continue
                validSaltEntries += salt to concM
                for (stoich in salt.ions) {
                    val ion = stoich.ion
                    val key = "std|${ion.symbol}|${ion.charge}"
                    val ionConcM = concM * stoich.coefficient
                    val existing = ionMap[key]
                    if (existing == null) {
                        ionMap[key] = AggregatedIon(ion.symbol, ion.charge, ion.kiellandPm, ionConcM, isCustom = false)
                    } else {
                        existing.molarityM += ionConcM
                    }
                }
            }
        }

        val ionicStrengthM = 0.5 * ionMap.values.sumOf { it.molarityM * it.charge * it.charge.toDouble() }
        val sqrtI = sqrt(ionicStrengthM.coerceAtLeast(0.0))
        val activeModel = selectActiveModel(modelMode, ionicStrengthM)
        val kappaInv = debyeLengthNm(ionicStrengthM, constants)

        val ionRows = ionMap.values
            .sortedWith(compareByDescending<AggregatedIon> { it.charge > 0 }.thenByDescending { abs(it.charge) }.thenBy { it.symbol })
            .map { agg ->
                val gamma = activityCoefficient(activeModel, agg.charge, agg.kiellandPm, ionicStrengthM, constants)
                IonActivityRow(
                    symbol = agg.symbol,
                    charge = agg.charge,
                    kiellandPm = agg.kiellandPm,
                    molarityM = agg.molarityM,
                    gamma = gamma,
                    activityM = gamma * agg.molarityM,
                    isCustom = agg.isCustom
                )
            }

        // Electroneutrality check (mainly relevant when custom ions are added)
        val posEq = ionRows.filter { it.charge > 0 }.sumOf { it.molarityM * it.charge }
        val negEq = ionRows.filter { it.charge < 0 }.sumOf { it.molarityM * abs(it.charge) }
        val maxEq = maxOf(posEq, negEq)
        val imbalanceRatio = if (maxEq > 0.0) abs(posEq - negEq) / maxEq else null
        val chargeWarning = if (imbalanceRatio != null && imbalanceRatio > 0.02) {
            "Electroneutrality imbalance (${formatNumber(imbalanceRatio * 100, 1)}%): " +
                "Σ(+)=${formatConcCompact(posEq)} eq/L vs Σ(−)=${formatConcCompact(negEq)} eq/L."
        } else {
            null
        }

        // Mean activity coefficient γ± for single-salt solutions (same salt even if entered twice)
        val uniqueSaltIds = validSaltEntries.map { it.first.id }.distinct()
        val hasCustom = ionRows.any { it.isCustom }
        val (meanGamma, meanLabel, meanSubtitle) = if (ionRows.isEmpty() || ionicStrengthM <= 0.0) {
            Triple(null, "—", "Add an electrolyte")
        } else if (uniqueSaltIds.size == 1 && !hasCustom) {
            val salt = validSaltEntries.first().first
            val cationStoich = salt.ions.firstOrNull { it.ion.charge > 0 }
            val anionStoich = salt.ions.firstOrNull { it.ion.charge < 0 }
            val gammaPlus = cationStoich?.let { s ->
                ionRows.firstOrNull { it.symbol == s.ion.symbol && it.charge == s.ion.charge }?.gamma
            }
            val gammaMinus = anionStoich?.let { s ->
                ionRows.firstOrNull { it.symbol == s.ion.symbol && it.charge == s.ion.charge }?.gamma
            }
            if (cationStoich != null && anionStoich != null && gammaPlus != null && gammaMinus != null) {
                val nuPlus = cationStoich.coefficient.toDouble()
                val nuMinus = anionStoich.coefficient.toDouble()
                val gPm = (gammaPlus.pow(nuPlus) * gammaMinus.pow(nuMinus)).pow(1.0 / (nuPlus + nuMinus))
                Triple(gPm, formatNumber(gPm, 4), "${salt.formula} (single salt)")
            } else {
                Triple(null, "N/A", "See per-ion γᵢ below")
            }
        } else {
            Triple(null, "Mixed", "Use per-ion γᵢ below")
        }

        return IonicCalculationResult(
            constants = constants,
            ionicStrengthM = ionicStrengthM,
            ionicStrengthMm = ionicStrengthM * 1000.0,
            sqrtI = sqrtI,
            debyeLengthNm = kappaInv,
            selectedMode = modelMode,
            activeModel = activeModel,
            exceedsDaviesRange = ionicStrengthM > 0.5,
            meanGammaPm = meanGamma,
            meanGammaLabel = meanLabel,
            meanGammaSubtitle = meanSubtitle,
            chargeBalanceRatio = imbalanceRatio,
            chargeBalanceWarning = chargeWarning,
            ions = ionRows
        )
    }

    fun formatNumber(value: Double, decimals: Int = 3): String {
        if (!value.isFinite()) return "—"
        return String.format(Locale.US, "%.${decimals}f", value)
    }

    fun formatConcCompact(molarityM: Double): String {
        if (!molarityM.isFinite() || molarityM <= 0.0) return "0"
        return when {
            molarityM >= 0.1 -> String.format(Locale.US, "%.4f M", molarityM)
            molarityM >= 1e-3 -> String.format(Locale.US, "%.2f mM", molarityM * 1000.0)
            molarityM >= 1e-6 -> String.format(Locale.US, "%.2f µM", molarityM * 1e6)
            else -> String.format(Locale.US, "%.2e M", molarityM)
        }
    }

    fun formatIonicStrengthM(valueM: Double): String {
        if (!valueM.isFinite() || valueM <= 0.0) return "0.0000"
        return when {
            valueM >= 0.01 -> String.format(Locale.US, "%.4f", valueM)
            valueM >= 1e-4 -> String.format(Locale.US, "%.5f", valueM)
            else -> String.format(Locale.US, "%.2e", valueM)
        }
    }

    fun formatChargeTag(charge: Int): String = when {
        charge > 1 -> "+$charge"
        charge == 1 -> "+1"
        charge == 0 -> "0"
        else -> charge.toString()
    }
}
