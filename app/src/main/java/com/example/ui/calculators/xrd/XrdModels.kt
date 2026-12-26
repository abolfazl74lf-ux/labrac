package com.example.ui.calculators.xrd

import java.util.UUID
import kotlin.math.abs

enum class XrdTab(val title: String) {
    DIGITIZER_PEAKS("Digitizer & Peaks"),
    PHASE_ID("Phase ID"),
    SCHERRER_WH("Scherrer & W–H")
}

enum class XrdAnode(
    val shortLabel: String,
    val displayLabel: String,
    val wavelengthA: Double
) {
    CU_KA("Cu Kα", "Cu Kα (1.5406 Å)", 1.5406),
    CU_KA_AVG("Cu Kα avg", "Cu Kα avg (1.5418 Å)", 1.5418),
    CO_KA("Co Kα", "Co Kα (1.7890 Å)", 1.7890),
    MO_KA("Mo Kα", "Mo Kα (0.7107 Å)", 0.7107),
    FE_KA("Fe Kα", "Fe Kα (1.9360 Å)", 1.9360),
    CR_KA("Cr Kα", "Cr Kα (2.2897 Å)", 2.2897),
    CUSTOM("Custom λ", "Custom λ", 1.5406)
}

enum class XrdSourceMode(val label: String) {
    PHOTO("Photo"),
    RAW_XY("Raw XY")
}

enum class XrdDigitizerMode(val label: String) {
    CALIBRATE("Calibrate"),
    PICK_PEAKS("Pick Peaks"),
    MEASURE_FWHM("Measure FWHM")
}

enum class XrdCalCorner(val label: String) {
    ORIGIN("Origin (2θ Min, I Min)"),
    X_MAX("X-Max (2θ Max, I Min)"),
    Y_MAX("Y-Max (2θ Min, I Max)")
}

enum class XrdPeakSortMode(val label: String) {
    TWO_THETA("2θ (°)"),
    INTENSITY("I/I₀ (%)")
}

data class XrdNormPoint(
    val u: Float,
    val v: Float
)

/**
 * Free 2D affine calibration defined by 3 draggable corner crosshairs:
 * Origin = (2θ Min, I Min), X-Max = (2θ Max, I Min), Y-Max = (2θ Min, I Max).
 * Handles photographed/tilted XRD axes cleanly via 2x2 determinant inversion.
 */
data class XrdCalibration2D(
    val origin: XrdNormPoint = XrdNormPoint(0.10f, 0.84f),
    val xMax: XrdNormPoint = XrdNormPoint(0.95f, 0.84f),
    val yMax: XrdNormPoint = XrdNormPoint(0.10f, 0.10f),
    val twoThetaMin: Double = 10.0,
    val twoThetaMax: Double = 80.0,
    val intensityMin: Double = 0.0,
    val intensityMax: Double = 100.0
) {
    fun normToData(u: Float, v: Float): Pair<Double, Double>? {
        val ux = (xMax.u - origin.u).toDouble()
        val uy = (xMax.v - origin.v).toDouble()
        val vx = (yMax.u - origin.u).toDouble()
        val vy = (yMax.v - origin.v).toDouble()
        val det = ux * vy - uy * vx
        if (abs(det) < 1e-6) return null

        val dx = u.toDouble() - origin.u.toDouble()
        val dy = v.toDouble() - origin.v.toDouble()
        val fx = (dx * vy - dy * vx) / det
        val fy = (ux * dy - uy * dx) / det

        val twoTheta = twoThetaMin + fx * (twoThetaMax - twoThetaMin)
        val intensity = intensityMin + fy * (intensityMax - intensityMin)
        if (!twoTheta.isFinite() || !intensity.isFinite()) return null
        return twoTheta to intensity
    }

    fun dataToNorm(twoTheta: Double, intensity: Double): XrdNormPoint? {
        val spanX = twoThetaMax - twoThetaMin
        val spanY = intensityMax - intensityMin
        if (abs(spanX) < 1e-9 || abs(spanY) < 1e-9) return null
        val fx = ((twoTheta - twoThetaMin) / spanX).toFloat()
        val fy = ((intensity - intensityMin) / spanY).toFloat()
        val u = origin.u + fx * (xMax.u - origin.u) + fy * (yMax.u - origin.u)
        val v = origin.v + fx * (xMax.v - origin.v) + fy * (yMax.v - origin.v)
        if (!u.isFinite() || !v.isFinite()) return null
        return XrdNormPoint(u, v)
    }

    fun twoThetaToNormOnBaseline(twoTheta: Double, intensity: Double = intensityMin): XrdNormPoint? =
        dataToNorm(twoTheta, intensity)
}

data class XrdXyPoint(
    val twoTheta: Double,
    val intensity: Double
)

data class XrdPeak(
    val id: String = "pk_${UUID.randomUUID().toString().take(8)}",
    val twoThetaDeg: Double,
    val rawIntensity: Double,
    val relIntensity: Double = rawIntensity,
    val fwhmDeg: Double? = null,
    val fwhmLeftDeg: Double? = null,
    val fwhmRightDeg: Double? = null,
    val normU: Float? = null,
    val normV: Float? = null
)

/**
 * Overlay hook reserved for Step 2: color-coded reference phase stick patterns (hkl)
 * rendered directly over the XRD image or raw XY plot.
 */
data class XrdOverlayStick(
    val twoThetaDeg: Double,
    val relIntensity: Double,
    val hklLabel: String
)

data class XrdOverlayPhase(
    val id: String,
    val phaseName: String,
    val colorArgb: Long,
    val sticks: List<XrdOverlayStick>
)

data class XrdPatternProfile(
    val id: String = "xrd_${UUID.randomUUID().toString().take(8)}",
    val title: String,
    val notes: String = "",
    val anodeName: String = XrdAnode.CU_KA.name,
    val customLambdaA: Double = 1.5406,
    val sourceModeName: String = XrdSourceMode.PHOTO.name,
    val peakCount: Int = 0,
    val topPhaseLabel: String? = null,
    val topPhaseScorePct: Int? = null,
    val updatedAtMs: Long = System.currentTimeMillis()
) {
    fun resolveAnode(): XrdAnode =
        XrdAnode.entries.firstOrNull { it.name == anodeName } ?: XrdAnode.CU_KA

    fun resolveSourceMode(): XrdSourceMode =
        XrdSourceMode.entries.firstOrNull { it.name == sourceModeName } ?: XrdSourceMode.PHOTO

    fun effectiveLambdaA(): Double {
        val anode = resolveAnode()
        return if (anode == XrdAnode.CUSTOM && customLambdaA > 0.05) customLambdaA else anode.wavelengthA
    }
}

data class XrdPatternWorkspace(
    val profileId: String,
    val anodeName: String = XrdAnode.CU_KA.name,
    val customLambdaA: Double = 1.5406,
    val sourceModeName: String = XrdSourceMode.PHOTO.name,
    val calibration: XrdCalibration2D = XrdMathEngine.defaultSampleCalibration(),
    val peaks: List<XrdPeak> = emptyList(),
    val rawXyPoints: List<XrdXyPoint> = emptyList(),
    val prominencePct: Double = 6.0,
    val peakSortModeName: String = XrdPeakSortMode.TWO_THETA.name,
    val photoFileName: String? = null,
    // Step 2: nullable fields for safe Gson migration of Phase ID state
    val matchToleranceDeg: Double? = null,
    val overlayPhaseIds: List<String>? = null,
    val acceptedPhaseIds: List<String>? = null,
    val showStickOverlay: Boolean? = null,
    // Step 4: nullable fields for safe Gson migration of Scherrer / W-H / Crystallinity state
    val scherrerK: Double? = null,
    val betaInstDeg: Double? = null,
    val broadeningModelName: String? = null,
    val useCustomScherrerPeaks: Boolean? = null,
    val scherrerCustomPeaks: List<ScherrerInputPeak>? = null,
    val ciMethodName: String? = null,
    val ciAc: String? = null,
    val ciAa: String? = null,
    val ciI200: String? = null,
    val ciIam: String? = null
) {
    fun resolveAnode(): XrdAnode =
        XrdAnode.entries.firstOrNull { it.name == anodeName } ?: XrdAnode.CU_KA

    fun resolveSourceMode(): XrdSourceMode =
        XrdSourceMode.entries.firstOrNull { it.name == sourceModeName } ?: XrdSourceMode.PHOTO

    fun resolveSortMode(): XrdPeakSortMode =
        XrdPeakSortMode.entries.firstOrNull { it.name == peakSortModeName } ?: XrdPeakSortMode.TWO_THETA

    fun effectiveLambdaA(): Double {
        val anode = resolveAnode()
        return if (anode == XrdAnode.CUSTOM && customLambdaA > 0.05) customLambdaA else anode.wavelengthA
    }
}

enum class XrdAxisBoundField(val label: String, val unit: String) {
    TWO_THETA_MIN("2θ Min", "°"),
    TWO_THETA_MAX("2θ Max", "°"),
    INTENSITY_MIN("I Min", "a.u."),
    INTENSITY_MAX("I Max", "a.u.")
}
