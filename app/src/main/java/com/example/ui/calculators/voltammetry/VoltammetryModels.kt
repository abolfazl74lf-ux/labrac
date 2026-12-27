package com.example.ui.calculators.voltammetry

import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

enum class VoltammetryTab(val title: String) {
    CV_DIGITIZER("CV Digitizer"),
    RANDLES_SEVCIK("Randles–Ševčík"),
    TAFEL("Tafel & η"),
    SUPERCAP_GCD("Supercap / GCD")
}

enum class CvScanType(val shortLabel: String) {
    CV("CV"),
    TAFEL("Tafel"),
    GCD("GCD")
}

enum class CvToolMode(val label: String) {
    CALIBRATE("Calibrate"),
    TRACE_LOOP("Trace"),
    ADJUST("Adjust"),
    PEAKS("Peaks (Epa/Epc)")
}

enum class CvCalibrationCorner(val label: String) {
    ORIGIN("Origin"),
    X_MAX("E Max"),
    Y_MAX("I Max")
}

enum class CvCurrentUnit(val label: String) {
    MICROAMPS("µA"),
    MILLIAMPS("mA"),
    AMPS("A"),
    MA_CM2("mA/cm²")
}

enum class CvPotentialUnit(val label: String) {
    VOLTS("V"),
    MILLIVOLTS("mV")
}

enum class CvRefElectrode(val label: String) {
    AG_AGCL("Ag/AgCl"),
    SCE("SCE"),
    RHE("RHE"),
    SHE("SHE")
}

enum class CvPeakKind(val shortLabel: String, val fullLabel: String, val isBaseline: Boolean = false) {
    ANODIC_PEAK("Epa", "Anodic Peak (Epa/Ipa)"),
    CATHODIC_PEAK("Epc", "Cathodic Peak (Epc/Ipc)"),
    ANODIC_BASELINE("BL-a", "Anodic Baseline Anchor", isBaseline = true),
    CATHODIC_BASELINE("BL-c", "Cathodic Baseline Anchor", isBaseline = true)
}

enum class CvAxisBoundField(val label: String) {
    E_MIN("E Min"),
    E_MAX("E Max"),
    I_MIN("I Min"),
    I_MAX("I Max")
}

data class CvNormPoint(
    val u: Float,
    val v: Float
)

data class CvDataPoint(
    val e: Double,
    val i: Double
)

/**
 * Free 2D affine calibration mapping normalized image space (u, v) in [0, 1]
 * to electrochemical data space (E, I). Handles slight plot rotation or tilt.
 */
data class CvCalibration2D(
    val origin: CvNormPoint = CvNormPoint(0.14f, 0.84f),
    val xMax: CvNormPoint = CvNormPoint(0.93f, 0.84f),
    val yMax: CvNormPoint = CvNormPoint(0.14f, 0.12f),
    val eMin: Double = -0.2,
    val eMax: Double = 0.7,
    val iMin: Double = -80.0,
    val iMax: Double = 80.0
) {
    fun normToData(p: CvNormPoint): CvDataPoint? {
        val vxu = (xMax.u - origin.u).toDouble()
        val vxv = (xMax.v - origin.v).toDouble()
        val vyu = (yMax.u - origin.u).toDouble()
        val vyv = (yMax.v - origin.v).toDouble()
        val det = vxu * vyv - vxv * vyu
        if (abs(det) < 1e-8) return null

        val du = (p.u - origin.u).toDouble()
        val dv = (p.v - origin.v).toDouble()
        val s = (du * vyv - dv * vyu) / det
        val t = (vxu * dv - vxv * du) / det
        val eVal = eMin + s * (eMax - eMin)
        val iVal = iMin + t * (iMax - iMin)
        if (!eVal.isFinite() || !iVal.isFinite()) return null
        return CvDataPoint(eVal, iVal)
    }

    fun dataToNorm(eVal: Double, iVal: Double): CvNormPoint? {
        val de = eMax - eMin
        val di = iMax - iMin
        if (abs(de) < 1e-12 || abs(di) < 1e-12) return null
        val s = (eVal - eMin) / de
        val t = (iVal - iMin) / di
        val u = origin.u + s * (xMax.u - origin.u) + t * (yMax.u - origin.u)
        val v = origin.v + s * (xMax.v - origin.v) + t * (yMax.v - origin.v)
        if (!u.isFinite() || !v.isFinite()) return null
        return CvNormPoint(u.toFloat().coerceIn(0f, 1f), v.toFloat().coerceIn(0f, 1f))
    }
}

data class CvTraceNode(
    val id: String = UUID.randomUUID().toString(),
    val point: CvNormPoint
)

data class CvPeakPin(
    val id: String = UUID.randomUUID().toString(),
    val kind: CvPeakKind,
    val point: CvNormPoint
)

enum class CvReversibilityStatus(val label: String) {
    REVERSIBLE("Reversible"),
    QUASI_REVERSIBLE("Quasi-Reversible"),
    IRREVERSIBLE("Irreversible")
}

data class VoltammetryScanProfile(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val scanType: String = CvScanType.CV.name,
    val scanRateMvS: Double = 50.0,
    val electronCountN: Int = 1,
    val currentUnit: String = CvCurrentUnit.MICROAMPS.name,
    val potentialUnit: String = CvPotentialUnit.VOLTS.name,
    val refElectrode: String = CvRefElectrode.AG_AGCL.name,
    val activeMassMg: Double? = null,
    val electrodeAreaCm2: Double? = null,
    val imagePath: String? = null,
    val isSampleChart: Boolean = false,
    val calibration: CvCalibration2D = CvCalibration2D(),
    val traceNodes: List<CvTraceNode> = emptyList(),
    val peakPins: List<CvPeakPin> = emptyList(),
    val notes: String = "",
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    fun scanTypeEnum(): CvScanType =
        CvScanType.entries.firstOrNull { it.name == scanType } ?: CvScanType.CV

    fun currentUnitEnum(): CvCurrentUnit =
        CvCurrentUnit.entries.firstOrNull { it.name == currentUnit } ?: CvCurrentUnit.MICROAMPS

    fun potentialUnitEnum(): CvPotentialUnit =
        CvPotentialUnit.entries.firstOrNull { it.name == potentialUnit } ?: CvPotentialUnit.VOLTS

    fun refElectrodeEnum(): CvRefElectrode =
        CvRefElectrode.entries.firstOrNull { it.name == refElectrode } ?: CvRefElectrode.AG_AGCL

    fun safeElectronCount(): Int = electronCountN.coerceIn(1, 8)
}

data class CvMetricsSummary(
    val epa: Double?,
    val epaVolts: Double?,
    val ipaRaw: Double?,
    val ipaEffective: Double?,
    val ipaIsBaselineCorrected: Boolean,
    val epc: Double?,
    val epcVolts: Double?,
    val ipcRaw: Double?,
    val ipcEffective: Double?,
    val ipcIsBaselineCorrected: Boolean,
    val deltaEpMv: Double?,
    val theoreticalDeltaEpMv: Double,
    val reversibilityStatus: CvReversibilityStatus?,
    val reversibilityLabel: String?,
    val eHalf: Double?,
    val eHalfVolts: Double?,
    val peakCurrentRatio: Double?,
    val loopAreaRaw: Double?,       // ∮ I dE in (currentUnit * potentialUnit)
    val loopAreaAV: Double?,        // ∮ I dE converted to A·V (when absolute current known)
    val loopAreaMaV: Double?,       // ∮ I dE converted to mA·V (or mA·V/cm² if mA/cm² without area)
    val isLoopAreaPerCm2: Boolean,
    val deltaVVolts: Double?,
    val integratedChargeC: Double?, // Q = A_loop / (2 * nu_V_s)
    val specificCapacitanceFg: Double?,
    val arealCapacitanceMfCm2: Double?
)

object VoltammetryMathEngine {

    const val NERNST_25C_MV = 59.16

    fun parseDouble(raw: String): Double? {
        val cleaned = raw.trim().replace(',', '.')
        if (cleaned.isEmpty()) return null
        return cleaned.toDoubleOrNull()?.takeIf { it.isFinite() }
    }

    fun formatCompact(value: Double, decimals: Int = 2): String {
        if (!value.isFinite()) return "—"
        val str = String.format(Locale.US, "%.${decimals}f", value)
        return if (str.contains('.')) str.trimEnd('0').trimEnd('.') else str
    }

    fun potentialToVolts(value: Double, unit: CvPotentialUnit): Double =
        if (unit == CvPotentialUnit.MILLIVOLTS) value / 1000.0 else value

    /**
     * Converts current to Amps when possible.
     * For mA/cm², multiplies by electrodeAreaCm2 if supplied; otherwise returns null.
     */
    fun currentToAmps(value: Double, unit: CvCurrentUnit, electrodeAreaCm2: Double?): Double? = when (unit) {
        CvCurrentUnit.MICROAMPS -> value * 1e-6
        CvCurrentUnit.MILLIAMPS -> value * 1e-3
        CvCurrentUnit.AMPS -> value
        CvCurrentUnit.MA_CM2 -> electrodeAreaCm2?.takeIf { it > 0.0 }?.let { value * 1e-3 * it }
    }

    /**
     * Computes closed-loop area ∮ I dE using the shoelace formula on calibrated polygon vertices.
     */
    fun computeClosedLoopArea(points: List<CvDataPoint>): Double? {
        if (points.size < 3) return null
        var sum = 0.0
        for (i in points.indices) {
            val a = points[i]
            val b = points[(i + 1) % points.size]
            sum += (a.e * b.i - b.e * a.i)
        }
        return abs(sum) * 0.5
    }

    fun computeCvMetrics(profile: VoltammetryScanProfile): CvMetricsSummary {
        val cal = profile.calibration
        val potUnit = profile.potentialUnitEnum()
        val curUnit = profile.currentUnitEnum()
        val n = profile.safeElectronCount()
        val theoreticalDeltaEp = NERNST_25C_MV / n.toDouble()

        val epaPin = profile.peakPins.firstOrNull { it.kind == CvPeakKind.ANODIC_PEAK }
        val epcPin = profile.peakPins.firstOrNull { it.kind == CvPeakKind.CATHODIC_PEAK }
        val blAPin = profile.peakPins.firstOrNull { it.kind == CvPeakKind.ANODIC_BASELINE }
        val blCPin = profile.peakPins.firstOrNull { it.kind == CvPeakKind.CATHODIC_BASELINE }

        val epaData = epaPin?.let { cal.normToData(it.point) }
        val epcData = epcPin?.let { cal.normToData(it.point) }
        val blAData = blAPin?.let { cal.normToData(it.point) }
        val blCData = blCPin?.let { cal.normToData(it.point) }

        val epaV = epaData?.let { potentialToVolts(it.e, potUnit) }
        val epcV = epcData?.let { potentialToVolts(it.e, potUnit) }

        val ipaBlCorr = epaData != null && blAData != null
        val ipcBlCorr = epcData != null && blCData != null
        val ipaEff = when {
            epaData == null -> null
            blAData != null -> epaData.i - blAData.i
            else -> epaData.i
        }
        val ipcEff = when {
            epcData == null -> null
            blCData != null -> epcData.i - blCData.i
            else -> epcData.i
        }

        val deltaEpMv = if (epaV != null && epcV != null) {
            abs(epaV - epcV) * 1000.0
        } else null

        val eHalf = if (epaData != null && epcData != null) {
            0.5 * (epaData.e + epcData.e)
        } else null
        val eHalfV = eHalf?.let { potentialToVolts(it, potUnit) }

        val peakRatio = if (ipaEff != null && ipcEff != null && abs(ipcEff) > 1e-12) {
            abs(ipaEff / ipcEff)
        } else null

        val revStatus: CvReversibilityStatus? = when {
            deltaEpMv != null -> when {
                deltaEpMv <= 75.0 / n -> CvReversibilityStatus.REVERSIBLE
                deltaEpMv <= 200.0 / n -> CvReversibilityStatus.QUASI_REVERSIBLE
                else -> CvReversibilityStatus.IRREVERSIBLE
            }
            (epaData != null) xor (epcData != null) -> CvReversibilityStatus.IRREVERSIBLE
            else -> null
        }

        val revLabel = revStatus?.label

        // Closed-loop integral (∮ I dE) from ~240 closed centripetal Catmull–Rom samples (exact vertices for 3–5 node boxes)
        val traceData = VoltammetrySplineEngine.sampleClosedLoopDataPoints(
            nodes = profile.traceNodes,
            calibration = cal,
            targetSampleCount = 240
        )
        val loopAreaRaw = computeClosedLoopArea(traceData)
        val deltaVVolts = if (traceData.size >= 3) {
            val eVals = traceData.map { potentialToVolts(it.e, potUnit) }
            (eVals.maxOrNull()!! - eVals.minOrNull()!!).takeIf { it > 1e-9 }
        } else null

        val nuVs = profile.scanRateMvS.takeIf { it > 0.0 }?.div(1000.0)
        val areaCm2 = profile.electrodeAreaCm2?.takeIf { it > 0.0 }
        val massG = profile.activeMassMg?.takeIf { it > 0.0 }?.div(1000.0)

        val isPerCm2Only = curUnit == CvCurrentUnit.MA_CM2 && areaCm2 == null
        val loopAreaAV: Double? = loopAreaRaw?.let { raw ->
            val vScale = if (potUnit == CvPotentialUnit.MILLIVOLTS) 1e-3 else 1.0
            val iToA = currentToAmps(1.0, curUnit, areaCm2)
            iToA?.let { raw * vScale * it }
        }
        val loopAreaMaV: Double? = loopAreaRaw?.let { raw ->
            val vScale = if (potUnit == CvPotentialUnit.MILLIVOLTS) 1e-3 else 1.0
            when (curUnit) {
                CvCurrentUnit.MICROAMPS -> raw * vScale * 1e-3
                CvCurrentUnit.MILLIAMPS -> raw * vScale
                CvCurrentUnit.AMPS -> raw * vScale * 1e3
                CvCurrentUnit.MA_CM2 -> if (areaCm2 != null) raw * vScale * areaCm2 else raw * vScale
            }
        }

        val integratedChargeC: Double? = if (loopAreaAV != null && nuVs != null) {
            loopAreaAV / (2.0 * nuVs)
        } else null

        val specificCapFg: Double? = if (loopAreaAV != null && nuVs != null && deltaVVolts != null && massG != null) {
            loopAreaAV / (2.0 * massG * nuVs * deltaVVolts)
        } else null

        val arealCapMfCm2: Double? = when {
            loopAreaAV != null && nuVs != null && deltaVVolts != null && areaCm2 != null ->
                (loopAreaAV / (2.0 * areaCm2 * nuVs * deltaVVolts)) * 1000.0
            isPerCm2Only && loopAreaMaV != null && nuVs != null && deltaVVolts != null ->
                // loopAreaMaV is mA·V/cm², dividing by (2 * nu_V_s * deltaV_V) yields mF/cm² directly!
                loopAreaMaV / (2.0 * nuVs * deltaVVolts)
            else -> null
        }

        return CvMetricsSummary(
            epa = epaData?.e,
            epaVolts = epaV,
            ipaRaw = epaData?.i,
            ipaEffective = ipaEff,
            ipaIsBaselineCorrected = ipaBlCorr,
            epc = epcData?.e,
            epcVolts = epcV,
            ipcRaw = epcData?.i,
            ipcEffective = ipcEff,
            ipcIsBaselineCorrected = ipcBlCorr,
            deltaEpMv = deltaEpMv,
            theoreticalDeltaEpMv = theoreticalDeltaEp,
            reversibilityStatus = revStatus,
            reversibilityLabel = revLabel,
            eHalf = eHalf,
            eHalfVolts = eHalfV,
            peakCurrentRatio = peakRatio,
            loopAreaRaw = loopAreaRaw,
            loopAreaAV = loopAreaAV,
            loopAreaMaV = loopAreaMaV,
            isLoopAreaPerCm2 = isPerCm2Only,
            deltaVVolts = deltaVVolts,
            integratedChargeC = integratedChargeC,
            specificCapacitanceFg = specificCapFg,
            arealCapacitanceMfCm2 = arealCapMfCm2
        )
    }

    /**
     * Parses pasted CSV/TSV potentiostat data (`E, I` columns, ignoring headers/comments).
     */
    fun parsePotentiostatCsv(raw: String): List<CvDataPoint> {
        val points = mutableListOf<CvDataPoint>()
        raw.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) return@forEach
            val tokens = trimmed.split(Regex("[,;\\t\\s]+")).filter { it.isNotBlank() }
            if (tokens.size < 2) return@forEach
            val eVal = tokens[0].replace(',', '.').toDoubleOrNull()
            val iVal = tokens[1].replace(',', '.').toDoubleOrNull()
            if (eVal != null && iVal != null && eVal.isFinite() && iVal.isFinite()) {
                points.add(CvDataPoint(eVal, iVal))
            }
        }
        return points
    }

    /**
     * Downsamples large potentiostat CSV datasets evenly to keep Canvas dragging responsive.
     */
    fun downsamplePoints(points: List<CvDataPoint>, maxPoints: Int = 90): List<CvDataPoint> {
        if (points.size <= maxPoints || maxPoints < 2) return points
        val out = ArrayList<CvDataPoint>(maxPoints)
        val step = (points.size - 1).toDouble() / (maxPoints - 1).toDouble()
        for (i in 0 until maxPoints) {
            out.add(points[(i * step).toInt().coerceIn(0, points.lastIndex)])
        }
        return out
    }

    fun summaryBadgeText(profile: VoltammetryScanProfile): String {
        val metrics = computeCvMetrics(profile)
        val dEp = metrics.deltaEpMv
        val cs = metrics.specificCapacitanceFg
        return when {
            dEp != null -> "ΔEp ${formatCompact(dEp, 0)} mV"
            cs != null -> "Cs ${formatCompact(cs, 0)} F/g"
            profile.traceNodes.size >= 3 -> "${profile.traceNodes.size} pts"
            profile.peakPins.isNotEmpty() -> "${profile.peakPins.size} pins"
            else -> "Ready"
        }
    }

    fun suggestedAxisBounds(points: List<CvDataPoint>): CvCalibration2D {
        val eMin = points.minOf { it.e }
        val eMax = points.maxOf { it.e }
        val iMin = points.minOf { it.i }
        val iMax = points.maxOf { it.i }
        val ePad = max(1e-4, (eMax - eMin) * 0.08)
        val iPad = max(1e-4, (iMax - iMin) * 0.12)
        return CvCalibration2D(
            origin = CvNormPoint(0.14f, 0.84f),
            xMax = CvNormPoint(0.93f, 0.84f),
            yMax = CvNormPoint(0.14f, 0.12f),
            eMin = eMin - ePad,
            eMax = eMax + ePad,
            iMin = min(iMin - iPad, 0.0 - iPad * 0.2),
            iMax = max(iMax + iPad, 0.0 + iPad * 0.2)
        )
    }
}
