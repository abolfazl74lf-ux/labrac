package com.example.ui.calculators.enzyme

import java.util.Locale
import kotlin.math.abs

enum class InhibitionMechanism(
    val displayName: String,
    val shortLabel: String
) {
    COMPETITIVE("Competitive", "Competitive"),
    NON_COMPETITIVE("Non-Competitive", "Non-Comp."),
    UNCOMPETITIVE("Uncompetitive", "Uncomp."),
    MIXED("Mixed Inhibition", "Mixed (α)")
}

enum class InhibitionChartMode(val label: String) {
    LINEWEAVER_BURK("Lineweaver–Burk"),
    MICHAELIS_MENTEN("Michaelis–Menten")
}

enum class Ic50Direction(val label: String) {
    IC50_TO_KI("IC50 → Ki"),
    KI_TO_IC50("Ki → IC50")
}

enum class InhibitionSampleKind(
    val title: String,
    val subtitle: String,
    val inhibitorConcText: String,
    val inhibitorUnit: SubstrateUnit
) {
    COMPETITIVE(
        title = "Competitive Inhibitor",
        subtitle = "Km↑, Vmax unchanged · [I] = 10 µM",
        inhibitorConcText = "10",
        inhibitorUnit = SubstrateUnit.UM
    ),
    NON_COMPETITIVE(
        title = "Non-Competitive Inhibitor",
        subtitle = "Vmax↓, Km unchanged · [I] = 25 µM",
        inhibitorConcText = "25",
        inhibitorUnit = SubstrateUnit.UM
    ),
    UNCOMPETITIVE(
        title = "Uncompetitive Inhibitor",
        subtitle = "Both Vmax↓ & Km↓ proportionally · [I] = 15 µM",
        inhibitorConcText = "15",
        inhibitorUnit = SubstrateUnit.UM
    )
}

data class InhibitionSamplePair(
    val kind: InhibitionSampleKind,
    val title: String,
    val inhibitorName: String,
    val substrateUnit: SubstrateUnit,
    val velocityUnit: VelocityUnit,
    val inhibitorConcText: String,
    val inhibitorUnit: SubstrateUnit,
    val controlRows: List<EnzymeDataRow>,
    val inhibitedRows: List<EnzymeDataRow>
)

object InhibitionSampleDatasets {

    fun createPair(kind: InhibitionSampleKind): InhibitionSamplePair {
        // Shared textbook control curve: Vmax = 2.0 µM/s, Km = 40.0 µM
        val control = listOf(
            EnzymeDataRow(sText = "10", vText = "0.400"),
            EnzymeDataRow(sText = "20", vText = "0.667"),
            EnzymeDataRow(sText = "40", vText = "1.000"),
            EnzymeDataRow(sText = "75", vText = "1.304"),
            EnzymeDataRow(sText = "120", vText = "1.500"),
            EnzymeDataRow(sText = "200", vText = "1.667"),
            EnzymeDataRow(sText = "350", vText = "1.795"),
            EnzymeDataRow(sText = "500", vText = "1.852")
        )
        return when (kind) {
            // [I] = 10 µM, Ki = 10 µM -> alpha = 2.0, alpha' = 1.0 -> Vmax^app = 2.0, Km^app = 80.0
            InhibitionSampleKind.COMPETITIVE -> InhibitionSamplePair(
                kind = kind,
                title = kind.title,
                inhibitorName = "Malonate Analog (Comp.)",
                substrateUnit = SubstrateUnit.UM,
                velocityUnit = VelocityUnit.UM_S,
                inhibitorConcText = "10",
                inhibitorUnit = SubstrateUnit.UM,
                controlRows = control,
                inhibitedRows = listOf(
                    EnzymeDataRow(sText = "10", vText = "0.222"),
                    EnzymeDataRow(sText = "20", vText = "0.400"),
                    EnzymeDataRow(sText = "40", vText = "0.667"),
                    EnzymeDataRow(sText = "75", vText = "0.968"),
                    EnzymeDataRow(sText = "120", vText = "1.200"),
                    EnzymeDataRow(sText = "200", vText = "1.429"),
                    EnzymeDataRow(sText = "350", vText = "1.628"),
                    EnzymeDataRow(sText = "500", vText = "1.724")
                )
            )
            // [I] = 25 µM, Ki = Ki' = 25 µM -> alpha = 2.0, alpha' = 2.0 -> Vmax^app = 1.0, Km^app = 40.0
            InhibitionSampleKind.NON_COMPETITIVE -> InhibitionSamplePair(
                kind = kind,
                title = kind.title,
                inhibitorName = "Allosteric Blocker (Non-Comp.)",
                substrateUnit = SubstrateUnit.UM,
                velocityUnit = VelocityUnit.UM_S,
                inhibitorConcText = "25",
                inhibitorUnit = SubstrateUnit.UM,
                controlRows = control,
                inhibitedRows = listOf(
                    EnzymeDataRow(sText = "10", vText = "0.200"),
                    EnzymeDataRow(sText = "20", vText = "0.333"),
                    EnzymeDataRow(sText = "40", vText = "0.500"),
                    EnzymeDataRow(sText = "75", vText = "0.652"),
                    EnzymeDataRow(sText = "120", vText = "0.750"),
                    EnzymeDataRow(sText = "200", vText = "0.833"),
                    EnzymeDataRow(sText = "350", vText = "0.897"),
                    EnzymeDataRow(sText = "500", vText = "0.926")
                )
            )
            // [I] = 15 µM, Ki' = 15 µM -> alpha = 1.0, alpha' = 2.0 -> Vmax^app = 1.0, Km^app = 20.0
            InhibitionSampleKind.UNCOMPETITIVE -> InhibitionSamplePair(
                kind = kind,
                title = kind.title,
                inhibitorName = "ES-Complex Trap (Uncomp.)",
                substrateUnit = SubstrateUnit.UM,
                velocityUnit = VelocityUnit.UM_S,
                inhibitorConcText = "15",
                inhibitorUnit = SubstrateUnit.UM,
                controlRows = control,
                inhibitedRows = listOf(
                    EnzymeDataRow(sText = "10", vText = "0.333"),
                    EnzymeDataRow(sText = "20", vText = "0.500"),
                    EnzymeDataRow(sText = "40", vText = "0.667"),
                    EnzymeDataRow(sText = "75", vText = "0.789"),
                    EnzymeDataRow(sText = "120", vText = "0.857"),
                    EnzymeDataRow(sText = "200", vText = "0.909"),
                    EnzymeDataRow(sText = "350", vText = "0.946"),
                    EnzymeDataRow(sText = "500", vText = "0.962")
                )
            )
        }
    }
}

data class InhibitionAnalysisResult(
    val dataSignature: String,
    val substrateUnit: SubstrateUnit,
    val velocityUnit: VelocityUnit,
    val inhibitorConcRaw: Double,
    val inhibitorUnit: SubstrateUnit,
    val inhibitorConcInSubstrateUnit: Double,
    val controlFit: EnzymeFitResult,
    val inhibitedFit: EnzymeFitResult,
    val controlVmax: Double,
    val controlKm: Double,
    val controlEff: Double,
    val inhibVmax: Double,
    val inhibKm: Double,
    val inhibEff: Double,
    val alpha: Double,
    val alphaPrime: Double,
    val mechanism: InhibitionMechanism,
    val kiInSubstrateUnit: Double?,
    val kiPrimeInSubstrateUnit: Double?,
    val isWeakInhibition: Boolean,
    val explanation: String
)

data class RatioCurvePoint(val sOverKm: Double, val ratio: Double)

data class Ic50ConversionResult(
    val direction: Ic50Direction,
    val mechanism: InhibitionMechanism,
    val inputMolar: Double,
    val outputMolar: Double,
    val sOverKm: Double,
    val chengPrusoffFactor: Double,
    val tightBindingApplied: Boolean,
    val isTightBindingRegime: Boolean,
    val formulaDisplay: String,
    val note: String,
    val ratioCurve: List<RatioCurvePoint>,
    val errorMessage: String? = null
)

object EnzymeInhibitionEngine {

    fun buildInhibitionSignature(
        assay: EnzymeAssay,
        inhibitorConcText: String,
        inhibitorUnit: SubstrateUnit,
        inhibitedRows: List<EnzymeDataRow>
    ): String {
        val sb = StringBuilder()
        sb.append(assay.id).append('|')
            .append(assay.substrateUnit).append('|')
            .append(assay.velocityUnit).append('|')
            .append(inhibitorConcText).append('|')
            .append(inhibitorUnit.name).append('|')
        assay.rows.forEach { sb.append(it.sText).append(',').append(it.vText).append(';') }
        sb.append("||")
        inhibitedRows.forEach { sb.append(it.sText).append(',').append(it.vText).append(';') }
        return sb.toString()
    }

    fun computeValidPointsFromRows(rows: List<EnzymeDataRow>): List<ValidEnzymePoint> =
        rows.mapNotNull { row ->
            val s = EnzymeMath.parseDouble(row.sText)?.takeIf { it > 0.0 } ?: return@mapNotNull null
            val v = EnzymeMath.parseDouble(row.vText)?.takeIf { it >= 0.0 } ?: return@mapNotNull null
            ValidEnzymePoint(row.id, s, v)
        }.sortedBy { it.s }

    fun analyzeInhibition(
        dataSignature: String,
        controlPoints: List<ValidEnzymePoint>,
        inhibitedPoints: List<ValidEnzymePoint>,
        inhibitorConcRaw: Double,
        inhibitorUnit: SubstrateUnit,
        substrateUnit: SubstrateUnit,
        velocityUnit: VelocityUnit
    ): Pair<InhibitionAnalysisResult?, String?> {
        if (controlPoints.size < 4) {
            return null to "Tab 1 Control ([I] = 0) needs at least 4 valid ([S], v₀) points (currently ${controlPoints.size})."
        }
        if (inhibitedPoints.size < 4) {
            return null to "Enter at least 4 valid inhibited ([S], v₀) points to diagnose mechanism (currently ${inhibitedPoints.size})."
        }
        if (!inhibitorConcRaw.isFinite() || inhibitorConcRaw <= 0.0) {
            return null to "Enter a positive inhibitor concentration [I] > 0."
        }

        val ctrlSuite = EnzymeKineticsEngine.fitAllModelsFromArrays(
            dataSignature = "$dataSignature#ctrl",
            s = DoubleArray(controlPoints.size) { controlPoints[it].s },
            v = DoubleArray(controlPoints.size) { controlPoints[it].v },
            substrateUnit = substrateUnit,
            velocityUnit = velocityUnit
        )
        val inhSuite = EnzymeKineticsEngine.fitAllModelsFromArrays(
            dataSignature = "$dataSignature#inh",
            s = DoubleArray(inhibitedPoints.size) { inhibitedPoints[it].s },
            v = DoubleArray(inhibitedPoints.size) { inhibitedPoints[it].v },
            substrateUnit = substrateUnit,
            velocityUnit = velocityUnit
        )

        val ctrlMm = ctrlSuite.results.firstOrNull { it.model == EnzymeModelType.MICHAELIS_MENTEN && it.succeeded }
            ?: return null to "Could not fit Michaelis–Menten curve to Control ([I] = 0) data."
        val inhMm = inhSuite.results.firstOrNull { it.model == EnzymeModelType.MICHAELIS_MENTEN && it.succeeded }
            ?: return null to "Could not fit Michaelis–Menten curve to Inhibited (+[I]) data."

        val cVmax = ctrlMm.rawParams["Vmax"] ?: return null to "Invalid Control Vmax."
        val cKm = ctrlMm.rawParams["Km"] ?: return null to "Invalid Control Km."
        val iVmax = inhMm.rawParams["Vmax"] ?: return null to "Invalid Inhibited Vmax."
        val iKm = inhMm.rawParams["Km"] ?: return null to "Invalid Inhibited Km."
        if (cVmax <= 0.0 || cKm <= 0.0 || iVmax <= 0.0 || iKm <= 0.0) {
            return null to "Fitted kinetic parameters must be positive."
        }

        val cEff = cVmax / cKm
        val iEff = iVmax / iKm
        val alpha = (iKm / iVmax) / (cKm / cVmax)
        val alphaPrime = cVmax / iVmax
        val iInSub = inhibitorConcRaw * (inhibitorUnit.toMolarFactor / substrateUnit.toMolarFactor)

        val alphaChanged = alpha > 1.15
        val alphaPrimeChanged = alphaPrime > 1.15
        val alphaNearOne = abs(alpha - 1.0) <= 0.15
        val alphaPrimeNearOne = abs(alphaPrime - 1.0) <= 0.15
        val relDiff = if (alphaPrime > 1e-9) abs(alpha - alphaPrime) / alphaPrime else Double.POSITIVE_INFINITY

        val mechanism: InhibitionMechanism
        var isWeak = false
        val ki: Double?
        val kiPrime: Double?
        val explanation: String

        when {
            alphaChanged && alphaPrimeNearOne -> {
                mechanism = InhibitionMechanism.COMPETITIVE
                ki = iInSub / (alpha - 1.0)
                kiPrime = null
                explanation = "Lineweaver–Burk lines intersect near the Y-axis (1/Vmax unchanged, slope α = ${fmt(alpha)}). Inhibitor competes with substrate for the free enzyme (E)."
            }
            alphaPrimeChanged && alphaNearOne -> {
                mechanism = InhibitionMechanism.UNCOMPETITIVE
                ki = null
                kiPrime = iInSub / (alphaPrime - 1.0)
                explanation = "Lineweaver–Burk lines are nearly parallel (slope α = ${fmt(alpha)}, intercept α′ = ${fmt(alphaPrime)}). Both Vmax and Km decrease proportionally via ES complex binding."
            }
            alphaPrimeChanged && relDiff <= 0.15 -> {
                mechanism = InhibitionMechanism.NON_COMPETITIVE
                ki = iInSub / (alphaPrime - 1.0)
                kiPrime = ki
                explanation = "Lineweaver–Burk lines intersect near the X-axis (Km unchanged, Vmax decreases). Equal affinity for free E and ES complex (α ≈ α′ ≈ ${fmt(alphaPrime)})."
            }
            alphaChanged && alphaPrimeChanged -> {
                mechanism = InhibitionMechanism.MIXED
                ki = iInSub / (alpha - 1.0)
                kiPrime = iInSub / (alphaPrime - 1.0)
                val siteHint = if (alpha > alphaPrime) {
                    "binds preferentially to free enzyme E (Ki < Ki′)."
                } else {
                    "binds preferentially to ES complex (Ki′ < Ki)."
                }
                explanation = "Both slope (α = ${fmt(alpha)}) and Y-intercept (α′ = ${fmt(alphaPrime)}) increased unevenly. Inhibitor $siteHint"
            }
            else -> {
                isWeak = true
                val dAlpha = abs(alpha - 1.0)
                val dAlphaPrime = abs(alphaPrime - 1.0)
                when {
                    alpha <= 1.05 && alphaPrime <= 1.05 -> {
                        mechanism = InhibitionMechanism.COMPETITIVE
                        ki = null
                        kiPrime = null
                        explanation = "Minimal inhibition detected (α = ${fmt(alpha)}, α′ = ${fmt(alphaPrime)}). Increase [I] or verify Control vs. Inhibited curves."
                    }
                    dAlpha >= dAlphaPrime * 1.4 -> {
                        mechanism = InhibitionMechanism.COMPETITIVE
                        ki = if (alpha > 1.01) iInSub / (alpha - 1.0) else null
                        kiPrime = null
                        explanation = "Weak/borderline shift leaning Competitive (α = ${fmt(alpha)}, α′ = ${fmt(alphaPrime)}). Confirm with a higher [I]."
                    }
                    dAlphaPrime >= dAlpha * 1.4 -> {
                        mechanism = InhibitionMechanism.UNCOMPETITIVE
                        ki = null
                        kiPrime = if (alphaPrime > 1.01) iInSub / (alphaPrime - 1.0) else null
                        explanation = "Weak/borderline shift leaning Uncompetitive (α = ${fmt(alpha)}, α′ = ${fmt(alphaPrime)}). Confirm with a higher [I]."
                    }
                    else -> {
                        mechanism = InhibitionMechanism.MIXED
                        ki = if (alpha > 1.01) iInSub / (alpha - 1.0) else null
                        kiPrime = if (alphaPrime > 1.01) iInSub / (alphaPrime - 1.0) else null
                        explanation = "Weak/borderline mixed shift (α = ${fmt(alpha)}, α′ = ${fmt(alphaPrime)}). Increase [I] for stronger separation."
                    }
                }
            }
        }

        return InhibitionAnalysisResult(
            dataSignature = dataSignature,
            substrateUnit = substrateUnit,
            velocityUnit = velocityUnit,
            inhibitorConcRaw = inhibitorConcRaw,
            inhibitorUnit = inhibitorUnit,
            inhibitorConcInSubstrateUnit = iInSub,
            controlFit = ctrlMm,
            inhibitedFit = inhMm,
            controlVmax = cVmax,
            controlKm = cKm,
            controlEff = cEff,
            inhibVmax = iVmax,
            inhibKm = iKm,
            inhibEff = iEff,
            alpha = alpha,
            alphaPrime = alphaPrime,
            mechanism = mechanism,
            kiInSubstrateUnit = ki?.takeIf { it.isFinite() && it > 0.0 },
            kiPrimeInSubstrateUnit = kiPrime?.takeIf { it.isFinite() && it > 0.0 },
            isWeakInhibition = isWeak,
            explanation = explanation
        ) to null
    }

    fun convertIc50Ki(
        direction: Ic50Direction,
        mechanism: InhibitionMechanism,
        inputValue: Double,
        inputUnit: SubstrateUnit,
        substrateConc: Double,
        substrateUnit: SubstrateUnit,
        km: Double,
        kmUnit: SubstrateUnit,
        mixedAlpha: Double = 2.0,
        tightBindingEnabled: Boolean = false,
        enzymeConc: Double? = null,
        enzymeUnit: EnzymeConcUnit = EnzymeConcUnit.UM
    ): Ic50ConversionResult {
        val curve = buildRatioCurve(mechanism, mixedAlpha)
        fun err(msg: String) = Ic50ConversionResult(
            direction = direction,
            mechanism = mechanism,
            inputMolar = 0.0,
            outputMolar = 0.0,
            sOverKm = 0.0,
            chengPrusoffFactor = 1.0,
            tightBindingApplied = false,
            isTightBindingRegime = false,
            formulaDisplay = "",
            note = "",
            ratioCurve = curve,
            errorMessage = msg
        )

        if (!inputValue.isFinite() || inputValue <= 0.0) {
            return err("Enter a positive ${if (direction == Ic50Direction.IC50_TO_KI) "IC50" else "Ki"} value.")
        }
        if (mechanism != InhibitionMechanism.NON_COMPETITIVE) {
            if (!substrateConc.isFinite() || substrateConc <= 0.0) return err("Enter a positive substrate concentration [S].")
            if (!km.isFinite() || km <= 0.0) return err("Enter a positive Michaelis constant Km.")
        }
        if (mechanism == InhibitionMechanism.MIXED && (!mixedAlpha.isFinite() || mixedAlpha <= 0.0)) {
            return err("Enter a positive mixed factor α = Ki′ / Ki.")
        }

        val inputM = inputUnit.toMolar(inputValue)
        val sM = if (substrateConc > 0.0) substrateUnit.toMolar(substrateConc) else 0.0
        val kmM = if (km > 0.0) kmUnit.toMolar(km) else 1.0
        val sOverKm = if (kmM > 0.0) sM / kmM else 0.0

        val factor = computeChengPrusoffFactor(mechanism, sOverKm, mixedAlpha)
        val etM = enzymeConc?.takeIf { it.isFinite() && it > 0.0 }?.let { enzymeUnit.toMolar(it) }

        val outputM: Double
        val ic50M: Double
        var tightApplied = false

        if (direction == Ic50Direction.IC50_TO_KI) {
            ic50M = inputM
            if (tightBindingEnabled && etM != null) {
                if (ic50M <= etM * 0.5) {
                    return err("Tight-binding limit: IC50 must be greater than [E]t / 2 (${formatMolarAuto(etM * 0.5)}) for a positive Ki.")
                }
                outputM = (ic50M - etM * 0.5) / factor
                tightApplied = true
            } else {
                outputM = ic50M / factor
            }
        } else {
            val kiM = inputM
            if (tightBindingEnabled && etM != null) {
                outputM = kiM * factor + etM * 0.5
                tightApplied = true
            } else {
                outputM = kiM * factor
            }
            ic50M = outputM
        }

        val isTightRegime = etM != null && ic50M > 0.0 && etM >= 0.2 * ic50M

        val formulaDisplay = when (mechanism) {
            InhibitionMechanism.COMPETITIVE -> when {
                direction == Ic50Direction.IC50_TO_KI && tightApplied -> "Ki = (IC50 − [E]t / 2) / (1 + [S]/Km)"
                direction == Ic50Direction.IC50_TO_KI -> "Ki = IC50 / (1 + [S]/Km)"
                tightApplied -> "IC50 = Ki · (1 + [S]/Km) + [E]t / 2"
                else -> "IC50 = Ki · (1 + [S]/Km)"
            }
            InhibitionMechanism.UNCOMPETITIVE -> when {
                direction == Ic50Direction.IC50_TO_KI && tightApplied -> "Ki′ = (IC50 − [E]t / 2) / (1 + Km/[S])"
                direction == Ic50Direction.IC50_TO_KI -> "Ki′ = IC50 / (1 + Km/[S])"
                tightApplied -> "IC50 = Ki′ · (1 + Km/[S]) + [E]t / 2"
                else -> "IC50 = Ki′ · (1 + Km/[S])"
            }
            InhibitionMechanism.NON_COMPETITIVE -> when {
                direction == Ic50Direction.IC50_TO_KI && tightApplied -> "Ki = IC50 − [E]t / 2"
                direction == Ic50Direction.IC50_TO_KI -> "Ki = IC50"
                tightApplied -> "IC50 = Ki + [E]t / 2"
                else -> "IC50 = Ki"
            }
            InhibitionMechanism.MIXED -> when {
                direction == Ic50Direction.IC50_TO_KI && tightApplied -> "Ki = (IC50 − [E]t / 2) · (1 + [S]/(α·Km)) / (1 + [S]/Km)"
                direction == Ic50Direction.IC50_TO_KI -> "Ki = IC50 · (1 + [S]/(α·Km)) / (1 + [S]/Km)"
                tightApplied -> "IC50 = Ki · (1 + [S]/Km) / (1 + [S]/(α·Km)) + [E]t / 2"
                else -> "IC50 = Ki · (1 + [S]/Km) / (1 + [S]/(α·Km))"
            }
        }

        val note = when {
            isTightRegime && !tightBindingEnabled ->
                "Active enzyme concentration [E]t is ≥ 20% of IC50. Enable Tight-Binding correction to avoid overestimating Ki."
            isTightRegime && tightBindingEnabled ->
                "Copeland/Morrison tight-binding correction applied (−[E]t / 2) because [E]t ≥ 0.2·IC50."
            mechanism == InhibitionMechanism.COMPETITIVE ->
                "At [S] = Km ([S]/Km = 1), IC50 is exactly 2× Ki. Higher [S] raises IC50 linearly."
            mechanism == InhibitionMechanism.UNCOMPETITIVE ->
                "High substrate ([S] ≫ Km) maximizes potency so IC50 approaches Ki′."
            mechanism == InhibitionMechanism.NON_COMPETITIVE ->
                "For pure non-competitive inhibitors (α = 1), IC50 is independent of substrate concentration."
            else ->
                "Mixed factor α = Ki′/Ki = ${fmt(mixedAlpha)}. As α → ∞ this approaches Competitive; α = 1 is Non-Competitive."
        }

        return Ic50ConversionResult(
            direction = direction,
            mechanism = mechanism,
            inputMolar = inputM,
            outputMolar = outputM,
            sOverKm = sOverKm,
            chengPrusoffFactor = factor,
            tightBindingApplied = tightApplied,
            isTightBindingRegime = isTightRegime,
            formulaDisplay = formulaDisplay,
            note = note,
            ratioCurve = curve
        )
    }

    fun computeChengPrusoffFactor(
        mechanism: InhibitionMechanism,
        sOverKm: Double,
        mixedAlpha: Double = 2.0
    ): Double {
        val ratio = sOverKm.coerceAtLeast(1e-6)
        return when (mechanism) {
            InhibitionMechanism.COMPETITIVE -> 1.0 + ratio
            InhibitionMechanism.NON_COMPETITIVE -> 1.0
            InhibitionMechanism.UNCOMPETITIVE -> 1.0 + 1.0 / ratio
            InhibitionMechanism.MIXED -> {
                val a = mixedAlpha.coerceAtLeast(1e-4)
                (1.0 + ratio) / (1.0 + ratio / a)
            }
        }
    }

    fun buildRatioCurve(mechanism: InhibitionMechanism, mixedAlpha: Double = 2.0): List<RatioCurvePoint> {
        val count = 100
        val out = ArrayList<RatioCurvePoint>(count)
        for (i in 0 until count) {
            val t = i.toDouble() / (count - 1).toDouble()
            // Blend 0.1..10.0 so low [S]/Km curvature for uncompetitive is smooth
            val sOverKm = 0.1 + t * 9.9
            out.add(RatioCurvePoint(sOverKm, computeChengPrusoffFactor(mechanism, sOverKm, mixedAlpha)))
        }
        return out
    }

    fun secondaryUnitFor(unit: SubstrateUnit): SubstrateUnit = when (unit) {
        SubstrateUnit.NM -> SubstrateUnit.UM
        SubstrateUnit.UM -> SubstrateUnit.NM
        SubstrateUnit.MM -> SubstrateUnit.UM
    }

    fun fromMolar(molar: Double, unit: SubstrateUnit): Double = molar / unit.toMolarFactor

    fun formatValueInUnit(molar: Double, unit: SubstrateUnit): String =
        "${EnzymeKineticsEngine.formatParam(fromMolar(molar, unit))} ${unit.label}"

    fun formatMolarAuto(molar: Double): String = when {
        molar < 1e-6 -> "${EnzymeKineticsEngine.formatParam(molar / 1e-9)} nM"
        molar < 1e-3 -> "${EnzymeKineticsEngine.formatParam(molar / 1e-6)} µM"
        else -> "${EnzymeKineticsEngine.formatParam(molar / 1e-3)} mM"
    }

    fun buildShareReport(
        activeTab: EnzymeTab,
        assay: EnzymeAssay,
        fitSuite: EnzymeFitSuite?,
        inhibitionResult: InhibitionAnalysisResult?,
        inhibitedRows: List<EnzymeDataRow>,
        ic50Direction: Ic50Direction,
        ic50Result: Ic50ConversionResult?,
        ic50PrimaryUnit: SubstrateUnit,
        ic50InputText: String,
        ic50SubstrateText: String,
        ic50SubstrateUnit: SubstrateUnit,
        ic50KmText: String,
        ic50KmUnit: SubstrateUnit,
        ic50MixedAlphaText: String,
        ic50TightBindingEnabled: Boolean,
        ic50EnzymeText: String,
        ic50EnzymeUnit: EnzymeConcUnit
    ): String {
        val sb = StringBuilder()
        sb.appendLine("Enzyme Kinetics & Inhibition Report")
        sb.appendLine("Assay: ${assay.title}")
        if (assay.substrateName.isNotBlank()) sb.appendLine("Substrate: ${assay.substrateName}")
        if (assay.inhibitorName.isNotBlank()) sb.appendLine("Inhibitor: ${assay.inhibitorName}")
        sb.appendLine("Tab: ${activeTab.title}")
        sb.appendLine()

        when (activeTab) {
            EnzymeTab.MM_HILL_FIT -> {
                val subUnit = assay.substrateUnitEnum()
                val velUnit = assay.velocityUnitEnum()
                sb.appendLine("Units: [S] = ${subUnit.label}, v₀ = ${velUnit.label}, [E]t = ${assay.enzymeConcText.ifBlank { "—" }} ${assay.enzymeConcUnitEnum().label}")
                if (fitSuite != null && fitSuite.results.any { it.succeeded }) {
                    sb.appendLine()
                    sb.appendLine("Ranked NLLS Model Comparison (AICc):")
                    sb.appendLine("Rank,Model,R2,AdjR2,AICc,DeltaAICc,WeightPct,Parameters")
                    fitSuite.results.forEachIndexed { idx, res ->
                        if (res.succeeded) {
                            val r2 = fmt(res.r2, 4)
                            val adj = if (res.adjR2.isFinite()) fmt(res.adjR2, 4) else "—"
                            val aicc = fmt(res.aicc, 2)
                            val delta = fmt(res.deltaAicc, 2)
                            val wt = fmt(res.akaikeWeightPct, 1)
                            sb.appendLine("${idx + 1},${res.model.displayName},$r2,$adj,$aicc,$delta,$wt,\"${res.primaryPreview}\"")
                        }
                    }
                    fitSuite.bestModel?.let { best ->
                        val vMax = best.rawParams["Vmax"]
                        val km = best.rawParams["Km"] ?: best.rawParams["K05"]
                        val et = EnzymeMath.parseDouble(assay.enzymeConcText)
                        if (vMax != null && km != null) {
                            val turnover = EnzymeMath.computeTurnover(vMax, km, subUnit, velUnit, et, assay.enzymeConcUnitEnum())
                            if (turnover != null) {
                                sb.appendLine()
                                sb.appendLine("Turnover Metrics (${best.model.shortName}):")
                                sb.appendLine("kcat = ${EnzymeKineticsEngine.formatParam(turnover.kCatPerSec)} s^-1")
                                sb.appendLine("kcat/Km = ${EnzymeKineticsEngine.formatScientific(turnover.kCatOverKmPerMs)} M^-1 s^-1")
                                if (turnover.isDiffusionLimited) sb.appendLine("Note: Near diffusion-controlled limit (≥ 10^8 M^-1 s^-1)")
                            }
                        }
                    }
                }
                sb.appendLine()
                sb.appendLine("Raw Data CSV ([S] ${subUnit.label}, v₀ ${velUnit.label}):")
                sb.appendLine("S,v0")
                EnzymeMath.computeValidPoints(assay).forEach { pt ->
                    sb.appendLine("${EnzymeMath.formatCompact(pt.s, 5)},${EnzymeMath.formatCompact(pt.v, 5)}")
                }
            }

            EnzymeTab.INHIBITION_LAB -> {
                if (inhibitionResult != null) {
                    val su = inhibitionResult.substrateUnit.label
                    val vu = inhibitionResult.velocityUnit.label
                    sb.appendLine("Inhibitor [I]: ${EnzymeKineticsEngine.formatParam(inhibitionResult.inhibitorConcRaw)} ${inhibitionResult.inhibitorUnit.label}")
                    sb.appendLine("Diagnosed Mechanism: ${inhibitionResult.mechanism.displayName}${if (inhibitionResult.isWeakInhibition) " (Borderline / Weak)" else ""}")
                    sb.appendLine("Slope factor α = ${fmt(inhibitionResult.alpha, 3)}")
                    sb.appendLine("Intercept factor α′ = ${fmt(inhibitionResult.alphaPrime, 3)}")
                    inhibitionResult.kiInSubstrateUnit?.let { sb.appendLine("Ki = ${EnzymeKineticsEngine.formatParam(it)} $su") }
                    inhibitionResult.kiPrimeInSubstrateUnit?.let { sb.appendLine("Ki′ = ${EnzymeKineticsEngine.formatParam(it)} $su") }
                    sb.appendLine()
                    sb.appendLine("Michaelis–Menten Parameters Comparison:")
                    sb.appendLine("Curve,Vmax ($vu),Km ($su),Vmax/Km,R2")
                    sb.appendLine("Control,${EnzymeKineticsEngine.formatParam(inhibitionResult.controlVmax)},${EnzymeKineticsEngine.formatParam(inhibitionResult.controlKm)},${EnzymeKineticsEngine.formatParam(inhibitionResult.controlEff)},${fmt(inhibitionResult.controlFit.r2, 4)}")
                    sb.appendLine("+ Inhibitor,${EnzymeKineticsEngine.formatParam(inhibitionResult.inhibVmax)},${EnzymeKineticsEngine.formatParam(inhibitionResult.inhibKm)},${EnzymeKineticsEngine.formatParam(inhibitionResult.inhibEff)},${fmt(inhibitionResult.inhibitedFit.r2, 4)}")
                    sb.appendLine()
                    sb.appendLine("Diagnosis: ${inhibitionResult.explanation}")
                }
                sb.appendLine()
                sb.appendLine("Paired Data CSV:")
                sb.appendLine("Curve,S,v0")
                EnzymeMath.computeValidPoints(assay).forEach { pt ->
                    sb.appendLine("Control,${EnzymeMath.formatCompact(pt.s, 5)},${EnzymeMath.formatCompact(pt.v, 5)}")
                }
                computeValidPointsFromRows(inhibitedRows).forEach { pt ->
                    sb.appendLine("Inhibited,${EnzymeMath.formatCompact(pt.s, 5)},${EnzymeMath.formatCompact(pt.v, 5)}")
                }
            }

            EnzymeTab.IC50_KI -> {
                sb.appendLine("Direction: ${ic50Direction.label}")
                if (ic50Result != null && ic50Result.errorMessage == null) {
                    val outLabel = if (ic50Direction == Ic50Direction.IC50_TO_KI) {
                        if (ic50Result.mechanism == InhibitionMechanism.UNCOMPETITIVE) "Ki′" else "Ki"
                    } else "IC50"
                    val inLabel = if (ic50Direction == Ic50Direction.IC50_TO_KI) "IC50" else {
                        if (ic50Result.mechanism == InhibitionMechanism.UNCOMPETITIVE) "Ki′" else "Ki"
                    }
                    val secUnit = secondaryUnitFor(ic50PrimaryUnit)
                    sb.appendLine("Mechanism: ${ic50Result.mechanism.displayName}")
                    sb.appendLine("Input $inLabel: $ic50InputText ${ic50PrimaryUnit.label}")
                    if (ic50Result.mechanism != InhibitionMechanism.NON_COMPETITIVE) {
                        sb.appendLine("[S]: $ic50SubstrateText ${ic50SubstrateUnit.label}")
                        sb.appendLine("Km: $ic50KmText ${ic50KmUnit.label}")
                        sb.appendLine("[S]/Km Ratio: ${fmt(ic50Result.sOverKm, 3)}")
                    }
                    if (ic50Result.mechanism == InhibitionMechanism.MIXED) {
                        sb.appendLine("Mixed Factor α (Ki′/Ki): $ic50MixedAlphaText")
                    }
                    if (ic50TightBindingEnabled) {
                        sb.appendLine("Tight-Binding [E]t: $ic50EnzymeText ${ic50EnzymeUnit.label} (Applied: ${ic50Result.tightBindingApplied})")
                    }
                    sb.appendLine()
                    sb.appendLine("Result: $outLabel = ${formatValueInUnit(ic50Result.outputMolar, ic50PrimaryUnit)} (${formatValueInUnit(ic50Result.outputMolar, secUnit)})")
                    sb.appendLine("Cheng–Prusoff Factor: ${fmt(ic50Result.chengPrusoffFactor, 3)}")
                    sb.appendLine("Equation: ${ic50Result.formulaDisplay}")
                    if (ic50Result.isTightBindingRegime) {
                        sb.appendLine("Warning: Tight-Binding Regime ([E]t ≥ 0.2·IC50)")
                    }
                } else {
                    sb.appendLine(ic50Result?.errorMessage ?: "Enter valid parameters to compute conversion.")
                }
            }
        }
        return sb.toString().trimEnd()
    }

    private fun fmt(v: Double, decimals: Int = 2): String =
        if (v.isFinite()) String.format(Locale.US, "%.${decimals}f", v) else "—"
}
