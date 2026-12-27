package com.example.data.ir

import java.util.UUID
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round

/**
 * Editable control node on the digitized FT-IR curve in normalized bitmap coordinates [0, 1] x [0, 1].
 */
data class IrControlNode(
    val id: String = UUID.randomUUID().toString(),
    val x: Float,
    val y: Float
) {
    fun toNormalizedPoint(): NormalizedPoint = NormalizedPoint(x, y)
}

/**
 * Full 2D calibration settings layered cleanly on top of the shared [IrCalibrationAxis]
 * (keeping [IrCalibrationAxis] and [IrMarker] unchanged for Raman compatibility).
 *
 * The 3 linked 2D calibration anchors in normalized bitmap space are:
 * - **Origin** (`axis.startAnchor.normalizedX`, `axis.resolvedStartY()`): maps to `(leftWavenumber, yMin)`
 * - **X-Max** (`axis.endAnchor.normalizedX`, `axis.resolvedEndY()`): maps to `(rightWavenumber, yMin)`
 * - **Y-Max** (`yMaxAnchorX`, `yMaxAnchorY`): maps to `(leftWavenumber, yMaxVal)`
 */
data class IrCalibration2D(
    val yMin: Float = 0f,
    val yMaxVal: Float = 100f,
    val yMaxAnchorX: Float = 0.08f,
    val yMaxAnchorY: Float = 0.08f,
    val yAxisMode: String = "%T"
) {
    val isTransmittance: Boolean get() = yAxisMode != "Abs"

    companion object {
        fun defaultForMode(mode: String, leftX: Float = 0.08f, topY: Float = 0.08f): IrCalibration2D {
            return if (mode == "Abs") {
                IrCalibration2D(
                    yMin = 0.0f,
                    yMaxVal = 2.0f,
                    yMaxAnchorX = leftX.coerceIn(0.001f, 0.999f),
                    yMaxAnchorY = topY.coerceIn(0.01f, 0.95f),
                    yAxisMode = "Abs"
                )
            } else {
                IrCalibration2D(
                    yMin = 0f,
                    yMaxVal = 100f,
                    yMaxAnchorX = leftX.coerceIn(0.001f, 0.999f),
                    yMaxAnchorY = topY.coerceIn(0.01f, 0.95f),
                    yAxisMode = "%T"
                )
            }
        }
    }
}

/**
 * Calibrated physical (wavenumber cm⁻¹, Y value in %T or Abs) point along a traced FT-IR curve.
 */
data class IrCurvePoint(
    val wavenumber: Float,
    val yValue: Float
)

/**
 * Auto-extracted absorption band peak detected from a traced FT-IR curve.
 */
data class IrExtractedPeak(
    val wavenumber: Float,
    val yValue: Float,
    val relativeIntensity: Float,
    val normX: Float,
    val normY: Float
)

/**
 * Pure Kotlin geometry, monotone cubic Hermite spline, and peak-extraction engine
 * for 2D FT-IR spectrum digitization (matching UV-Vis Band Gap's exact mathematical core).
 *
 * Supports reversed X axes (`4000 cm⁻¹` on left → `500 cm⁻¹` on right) and tilted photos.
 * Zero Android dependencies.
 */
object IrSplineEngine {

    private data class PlotPoint(val tx: Double, val ty: Double)

    /**
     * Converts normalized bitmap coords [p] `(u, v)` into calibrated unit plot coords `(tx, ty)`,
     * where `(0,0)` = Origin (`Left, Y Min`), `(1,0)` = X-Max (`Right, Y Min`), `(0,1)` = Y-Max (`Left, Y Max`).
     */
    private fun normToPlot(
        p: NormalizedPoint,
        axis: IrCalibrationAxis,
        cal2d: IrCalibration2D
    ): PlotPoint? {
        val ox = axis.startAnchor.normalizedX.toDouble()
        val oy = axis.resolvedStartY().toDouble()
        val ux = axis.endAnchor.normalizedX.toDouble() - ox
        val uy = axis.resolvedEndY().toDouble() - oy
        val vx = cal2d.yMaxAnchorX.toDouble() - ox
        val vy = cal2d.yMaxAnchorY.toDouble() - oy
        val det = ux * vy - uy * vx
        if (abs(det) < 1e-7) return null

        val dx = p.x.toDouble() - ox
        val dy = p.y.toDouble() - oy
        val tx = (dx * vy - dy * vx) / det
        val ty = (ux * dy - uy * dx) / det
        return PlotPoint(tx, ty)
    }

    /**
     * Converts calibrated unit plot coords `(tx, ty)` back to normalized bitmap coords `(u, v)`.
     */
    private fun plotToNorm(
        pt: PlotPoint,
        axis: IrCalibrationAxis,
        cal2d: IrCalibration2D
    ): NormalizedPoint {
        val ox = axis.startAnchor.normalizedX
        val oy = axis.resolvedStartY()
        val u = ox + pt.tx.toFloat() * (axis.endAnchor.normalizedX - ox) + pt.ty.toFloat() * (cal2d.yMaxAnchorX - ox)
        val v = oy + pt.tx.toFloat() * (axis.resolvedEndY() - oy) + pt.ty.toFloat() * (cal2d.yMaxAnchorY - oy)
        return NormalizedPoint(u.coerceIn(0f, 1f), v.coerceIn(0f, 1f))
    }

    /**
     * Computes physical Y value (`%T` or `Abs`) for normalized image point [point] using 3-point 2D affine calibration.
     */
    fun calculateYValue(
        point: NormalizedPoint,
        axis: IrCalibrationAxis,
        cal2d: IrCalibration2D
    ): Float {
        val pt = normToPlot(point, axis, cal2d) ?: return cal2d.yMaxVal
        val clampedTy = pt.ty.coerceIn(0.0, 1.0)
        val span = (cal2d.yMaxVal - cal2d.yMin).toDouble()
        return (cal2d.yMin + clampedTy * span).toFloat()
    }

    /**
     * Computes physical wavenumber (cm⁻¹) for normalized image point [point].
     * Respects optional 3-pt piecewise split calibration when [axis.midAnchor] is non-null.
     */
    fun calculateWavenumber2D(
        point: NormalizedPoint,
        axis: IrCalibrationAxis,
        cal2d: IrCalibration2D
    ): Float {
        if (axis.midAnchor != null) {
            return IrCalibrationEngine.calculateWavenumber(point.x, axis)
        }
        val pt = normToPlot(point, axis, cal2d) ?: return IrCalibrationEngine.calculateWavenumber(point.x, axis)
        val tx = pt.tx.coerceIn(0.0, 1.0)
        val raw = axis.startAnchor.wavenumber + tx * (axis.endAnchor.wavenumber - axis.startAnchor.wavenumber)
        val minWn = min(axis.startAnchor.wavenumber, axis.endAnchor.wavenumber)
        val maxWn = max(axis.startAnchor.wavenumber, axis.endAnchor.wavenumber)
        return round(raw.toFloat().coerceIn(minWn, maxWn) * 10f) / 10f
    }

    /**
     * Converts a normalized `(x, y)` peak tip position into relative absorption intensity `0..100%`:
     * - In `%T` mode: deeper downward dips correspond to higher absorption intensity (`(yMax - y) / (yMax - yMin) * 100`).
     * - In `Abs` mode: taller upward peaks correspond to higher intensity (`(y - yMin) / (yMax - yMin) * 100`).
     */
    fun calculateRelativeIntensity(
        point: NormalizedPoint,
        axis: IrCalibrationAxis,
        cal2d: IrCalibration2D
    ): Float {
        val pt = normToPlot(point, axis, cal2d) ?: return 50f
        val ty = pt.ty.coerceIn(0.0, 1.0).toFloat()
        val rel = if (cal2d.isTransmittance) (1f - ty) * 100f else ty * 100f
        return rel.coerceIn(0f, 100f)
    }

    /**
     * Converts a relative absorption intensity `0..100%` back into a normalized Y coordinate along the plot column at [normX].
     */
    fun normalizedYForIntensity(
        normX: Float,
        relativeIntensity: Float,
        axis: IrCalibrationAxis,
        cal2d: IrCalibration2D
    ): Float {
        val minX = min(axis.startAnchor.normalizedX, axis.endAnchor.normalizedX)
        val maxX = max(axis.startAnchor.normalizedX, axis.endAnchor.normalizedX)
        val spanX = (axis.endAnchor.normalizedX - axis.startAnchor.normalizedX)
        val tx = if (abs(spanX) < 1e-6f) 0f else ((normX.coerceIn(minX, maxX) - axis.startAnchor.normalizedX) / spanX).coerceIn(0f, 1f)
        val frac = (relativeIntensity.coerceIn(0f, 100f) / 100f)
        val ty = if (cal2d.isTransmittance) 1f - frac else frac
        return plotToNorm(PlotPoint(tx.toDouble(), ty.toDouble()), axis, cal2d).y
    }

    /**
     * Converts a raw freehand stroke into ~[targetMinNodes]..[targetMaxNodes] monotonically ordered
     * [IrControlNode] points inside the calibrated plot rectangle using curvature/slope-weighted RDP.
     * Defaults to `25..45` nodes to faithfully capture sharp FT-IR fingerprint dips (e.g., 1035, 1591, 1657, 3307 cm⁻¹).
     */
    fun simplifyAndResampleTrace(
        rawPoints: List<NormalizedPoint>,
        axis: IrCalibrationAxis,
        cal2d: IrCalibration2D,
        targetMinNodes: Int = 25,
        targetMaxNodes: Int = 45
    ): List<IrControlNode> {
        if (rawPoints.size < 2) return emptyList()

        // 1. Project & clamp into calibrated plot space [0, 1] x [0, 1]
        val clamped = rawPoints.mapNotNull { raw ->
            val p = normToPlot(raw, axis, cal2d) ?: return@mapNotNull null
            if (p.tx < -0.05 || p.tx > 1.05 || p.ty < -0.08 || p.ty > 1.08) null
            else PlotPoint(p.tx.coerceIn(0.0, 1.0), p.ty.coerceIn(0.0, 1.0))
        }
        if (clamped.size < 2) return emptyList()

        // 2. Sort monotonically by tx and merge tight near-duplicate X buckets smoothly
        val sorted = clamped.sortedBy { it.tx }
        val merged = mutableListOf<PlotPoint>()
        val binWidth = 0.0025
        var i = 0
        while (i < sorted.size) {
            val startX = sorted[i].tx
            var sumX = sorted[i].tx
            var sumY = sorted[i].ty
            var count = 1
            var j = i + 1
            while (j < sorted.size && sorted[j].tx - startX <= binWidth) {
                sumX += sorted[j].tx
                sumY += sorted[j].ty
                count++
                j++
            }
            merged.add(PlotPoint(sumX / count, sumY / count))
            i = j
        }
        if (merged.size < 2) return emptyList()
        if (merged.last().tx - merged.first().tx < 0.02) return emptyList()

        // 3. Slope & curvature-weighted Ramer–Douglas–Peucker preserving sharp IR dips/peaks
        var simplified = rdpSimplifyWithCurvatureWeight(merged, epsilon = 0.004)
        if (simplified.size > targetMaxNodes) {
            var low = 0.004
            var high = 0.25
            var best = simplified
            repeat(20) {
                val mid = (low + high) / 2.0
                val candidate = rdpSimplifyWithCurvatureWeight(merged, epsilon = mid)
                if (candidate.size > targetMaxNodes) {
                    low = mid
                } else {
                    best = candidate
                    high = mid
                }
            }
            simplified = best
        }

        // If still over max due to flat ties, prune lowest-error interior points
        val mutableNodes = simplified.toMutableList()
        while (mutableNodes.size > targetMaxNodes && mutableNodes.size > 3) {
            var minErr = Double.MAX_VALUE
            var removeIdx = 1
            for (k in 1 until mutableNodes.lastIndex) {
                val err = perpendicularDistance(mutableNodes[k], mutableNodes[k - 1], mutableNodes[k + 1])
                if (err < minErr) {
                    minErr = err
                    removeIdx = k
                }
            }
            mutableNodes.removeAt(removeIdx)
        }

        // 4. If too sparse, subdivide highest-curvature / widest segments so curves stay editable & sharp
        val xSpan = merged.last().tx - merged.first().tx
        val desiredMin = if (xSpan >= 0.35) targetMinNodes else max(6, (xSpan * 70.0).toInt().coerceAtMost(targetMinNodes))
        while (mutableNodes.size < desiredMin) {
            var bestSeg = -1
            var bestScore = -1.0
            for (k in 0 until mutableNodes.lastIndex) {
                val a = mutableNodes[k]
                val b = mutableNodes[k + 1]
                val dx = b.tx - a.tx
                if (dx < 0.008) continue
                val dy = abs(b.ty - a.ty)
                val arcLen = hypot(dx, dy)
                val slopeBoost = 1.0 + (dy / max(dx, 0.008)).coerceAtMost(5.0) * 0.30
                val score = arcLen * slopeBoost
                if (score > bestScore) {
                    bestScore = score
                    bestSeg = k
                }
            }
            if (bestSeg == -1) break
            val a = mutableNodes[bestSeg]
            val b = mutableNodes[bestSeg + 1]
            val midX = (a.tx + b.tx) / 2.0
            val midY = interpolateLinearY(merged, midX)
            mutableNodes.add(bestSeg + 1, PlotPoint(midX, midY))
        }

        return mutableNodes
            .sortedBy { it.tx }
            .map { pt ->
                val norm = plotToNorm(pt, axis, cal2d)
                IrControlNode(x = norm.x, y = norm.y)
            }
    }

    /**
     * Evaluates a smooth Fritsch–Carlson monotone cubic Hermite spline passing through [nodes].
     * Guarantees zero overshoot/ringing on flat baselines and sharp FT-IR dips.
     */
    fun evaluateMonotoneCubicSpline(
        nodes: List<IrControlNode>,
        samplesPerSegment: Int = 14
    ): List<NormalizedPoint> {
        if (nodes.isEmpty()) return emptyList()
        if (nodes.size == 1) return listOf(nodes[0].toNormalizedPoint())
        if (nodes.size == 2) return listOf(nodes[0].toNormalizedPoint(), nodes[1].toNormalizedPoint())

        val sorted = nodes.sortedBy { it.x }
        val n = sorted.size
        val xs = DoubleArray(n) { sorted[it].x.toDouble() }
        val ys = DoubleArray(n) { sorted[it].y.toDouble() }

        val h = DoubleArray(n - 1) { i -> (xs[i + 1] - xs[i]).coerceAtLeast(1e-6) }
        val d = DoubleArray(n - 1) { i -> (ys[i + 1] - ys[i]) / h[i] }
        val m = computeMonotoneTangents(d, h)

        val result = ArrayList<NormalizedPoint>((n - 1) * samplesPerSegment + 1)
        for (i in 0 until n - 1) {
            val steps = if (i == n - 2) samplesPerSegment else samplesPerSegment - 1
            for (s in 0..steps) {
                val t = s.toDouble() / samplesPerSegment.toDouble()
                val t2 = t * t
                val t3 = t2 * t
                val h00 = 2 * t3 - 3 * t2 + 1
                val h10 = t3 - 2 * t2 + t
                val h01 = -2 * t3 + 3 * t2
                val h11 = t3 - t2

                val x = xs[i] + t * h[i]
                val y = h00 * ys[i] + h10 * h[i] * m[i] + h01 * ys[i + 1] + h11 * h[i] * m[i + 1]
                result.add(NormalizedPoint(x.toFloat().coerceIn(0f, 1f), y.toFloat().coerceIn(0f, 1f)))
            }
        }
        return result
    }

    /**
     * Densely samples the refined monotone cubic spline into [targetPointCount] evenly spaced
     * `(wavenumber, yValue)` pairs sorted by **ascending** wavenumber (ready for Open Specy grid interpolation).
     */
    fun sampleCalibratedCurve(
        nodes: List<IrControlNode>,
        axis: IrCalibrationAxis,
        cal2d: IrCalibration2D,
        targetPointCount: Int = 220
    ): List<IrCurvePoint> {
        if (nodes.size < 2 || targetPointCount < 2) return emptyList()

        val plotPts = nodes.mapNotNull { normToPlot(it.toNormalizedPoint(), axis, cal2d) }
            .sortedBy { it.tx }
        if (plotPts.size < 2) return emptyList()

        // Collapse near-identical tx coordinates to prevent division blowups
        val deduped = mutableListOf<PlotPoint>()
        for (pt in plotPts) {
            if (deduped.isEmpty() || pt.tx - deduped.last().tx > 1e-4) {
                deduped.add(pt)
            } else {
                val prev = deduped.removeAt(deduped.lastIndex)
                deduped.add(PlotPoint((prev.tx + pt.tx) / 2.0, (prev.ty + pt.ty) / 2.0))
            }
        }
        if (deduped.size < 2) return emptyList()

        val n = deduped.size
        val xs = DoubleArray(n) { deduped[it].tx }
        val ys = DoubleArray(n) { deduped[it].ty }
        val h = DoubleArray(n - 1) { i -> (xs[i + 1] - xs[i]).coerceAtLeast(1e-6) }
        val d = DoubleArray(n - 1) { i -> (ys[i + 1] - ys[i]) / h[i] }
        val m = computeMonotoneTangents(d, h)

        val xMin = xs.first()
        val xMax = xs.last()
        if (xMax - xMin < 1e-5) return emptyList()

        val ySpan = (cal2d.yMaxVal - cal2d.yMin).toDouble()
        val output = ArrayList<IrCurvePoint>(targetPointCount)
        var seg = 0
        for (k in 0 until targetPointCount) {
            val tx = xMin + (k.toDouble() / (targetPointCount - 1).toDouble()) * (xMax - xMin)
            while (seg < n - 2 && tx > xs[seg + 1]) seg++

            val t = ((tx - xs[seg]) / h[seg]).coerceIn(0.0, 1.0)
            val t2 = t * t
            val t3 = t2 * t
            val h00 = 2 * t3 - 3 * t2 + 1
            val h10 = t3 - 2 * t2 + t
            val h01 = -2 * t3 + 3 * t2
            val h11 = t3 - t2

            val ty = (h00 * ys[seg] + h10 * h[seg] * m[seg] + h01 * ys[seg + 1] + h11 * h[seg] * m[seg + 1])
                .coerceIn(-0.05, 1.05)

            val wn = if (axis.midAnchor != null) {
                val normPt = plotToNorm(PlotPoint(tx, ty), axis, cal2d)
                IrCalibrationEngine.calculateWavenumber(normPt.x, axis)
            } else {
                (axis.startAnchor.wavenumber + tx * (axis.endAnchor.wavenumber - axis.startAnchor.wavenumber)).toFloat()
            }
            val yVal = (cal2d.yMin + ty * ySpan).toFloat()
            if (wn.isFinite() && yVal.isFinite()) {
                output.add(IrCurvePoint(wavenumber = wn, yValue = yVal))
            }
        }
        return output.sortedBy { it.wavenumber }
    }

    /**
     * Checks if [tapNorm] lands close to a spline segment between two existing control nodes.
     * Returns the projected insertion point on the curve if within [maxDistNorm], else null.
     */
    fun findCurveInsertionPoint(
        tapNorm: NormalizedPoint,
        nodes: List<IrControlNode>,
        maxDistNorm: Float = 0.045f
    ): NormalizedPoint? {
        if (nodes.size < 2) return null
        val splinePts = evaluateMonotoneCubicSpline(nodes, samplesPerSegment = 14)
        if (splinePts.size < 2) return null

        var bestDist = maxDistNorm
        var bestPoint: NormalizedPoint? = null
        for (i in 0 until splinePts.lastIndex) {
            val a = splinePts[i]
            val b = splinePts[i + 1]
            val proj = projectOntoSegment(tapNorm, a, b)
            val dist = hypot((tapNorm.x - proj.x).toDouble(), (tapNorm.y - proj.y).toDouble()).toFloat()
            if (dist < bestDist) {
                bestDist = dist
                bestPoint = proj
            }
        }
        return bestPoint
    }

    /**
     * Automatically detects prominent absorption peaks from a traced FT-IR curve.
     * Handles both `%T` (dips downward = high absorption) and `Abs` (peaks upward = high absorption).
     * Returns peaks sorted by descending wavenumber (`4000 → 500 cm⁻¹`) capped at [maxPeaks].
     */
    fun autoExtractPeaksFromTrace(
        nodes: List<IrControlNode>,
        axis: IrCalibrationAxis,
        cal2d: IrCalibration2D,
        minProminencePct: Float = 10f,
        minSeparationCm: Float = 28f,
        maxPeaks: Int = 18
    ): List<IrExtractedPeak> {
        val sampled = sampleCalibratedCurve(nodes, axis, cal2d, targetPointCount = 260)
        if (sampled.size < 9) return emptyList()

        // Convert to absorption-oriented values where higher = stronger absorption band
        val absRaw = DoubleArray(sampled.size) { i ->
            val y = sampled[i].yValue.toDouble()
            if (cal2d.isTransmittance) cal2d.yMaxVal.toDouble() - y else y - cal2d.yMin.toDouble()
        }

        // Subtract 5th percentile baseline (matches Open Specy preprocessing)
        val sortedAbs = absRaw.sorted()
        val p5Idx = ((sortedAbs.size - 1) * 0.05).toInt().coerceIn(0, sortedAbs.lastIndex)
        val baseline = sortedAbs[p5Idx]
        val shifted = DoubleArray(absRaw.size) { (absRaw[it] - baseline).coerceAtLeast(0.0) }
        val maxVal = shifted.maxOrNull() ?: 0.0
        if (maxVal < 1e-6) return emptyList()

        // Gently smooth with 3-point [0.25, 0.5, 0.25] kernel to suppress tiny finger jitter
        val smoothed = DoubleArray(shifted.size) { i ->
            when (i) {
                0 -> shifted[0]
                shifted.lastIndex -> shifted[i]
                else -> 0.25 * shifted[i - 1] + 0.5 * shifted[i] + 0.25 * shifted[i + 1]
            }
        }
        val normAbs = DoubleArray(smoothed.size) { (smoothed[it] / maxVal) * 100.0 }

        // Detect local maxima with prominence check
        data class Candidate(val idx: Int, val wn: Float, val yVal: Float, val intensityPct: Float, val prominence: Double)
        val candidates = mutableListOf<Candidate>()
        for (i in 2 until normAbs.lastIndex - 1) {
            val v = normAbs[i]
            if (v < minProminencePct) continue
            if (v >= normAbs[i - 1] && v >= normAbs[i + 1] && (v > normAbs[i - 1] || v > normAbs[i + 1])) {
                // Estimate local prominence against surrounding ±140 cm⁻¹ window minima
                val wn = sampled[i].wavenumber
                var leftMin = v
                var l = i - 1
                while (l >= 0 && wn - sampled[l].wavenumber <= 180f) {
                    if (normAbs[l] < leftMin) leftMin = normAbs[l]
                    if (normAbs[l] > v + 4.0) break
                    l--
                }
                var rightMin = v
                var r = i + 1
                while (r < normAbs.size && sampled[r].wavenumber - wn <= 180f) {
                    if (normAbs[r] < rightMin) rightMin = normAbs[r]
                    if (normAbs[r] > v + 4.0) break
                    r++
                }
                val prom = v - max(leftMin, rightMin)
                if (prom >= minProminencePct * 0.65) {
                    candidates.add(
                        Candidate(
                            idx = i,
                            wn = round(wn * 10f) / 10f,
                            yVal = sampled[i].yValue,
                            intensityPct = v.toFloat().coerceIn(5f, 100f),
                            prominence = prom
                        )
                    )
                }
            }
        }

        // Non-maximum suppression within minSeparationCm preferring strongest peaks
        val selected = mutableListOf<Candidate>()
        for (c in candidates.sortedByDescending { it.intensityPct * 0.65 + it.prominence * 0.35 }) {
            if (selected.none { abs(it.wn - c.wn) < minSeparationCm }) {
                selected.add(c)
                if (selected.size >= maxPeaks) break
            }
        }

        val ySpan = (cal2d.yMaxVal - cal2d.yMin).coerceAtLeast(1e-5f)
        val wnSpan = axis.endAnchor.wavenumber - axis.startAnchor.wavenumber
        return selected
            .sortedByDescending { it.wn }
            .map { c ->
                val tx = if (abs(wnSpan) < 1e-5f) 0.5 else ((c.wn - axis.startAnchor.wavenumber) / wnSpan).toDouble().coerceIn(0.0, 1.0)
                val ty = ((c.yVal - cal2d.yMin) / ySpan).toDouble().coerceIn(0.0, 1.0)
                val normPt = plotToNorm(PlotPoint(tx, ty), axis, cal2d)
                IrExtractedPeak(
                    wavenumber = c.wn,
                    yValue = c.yVal,
                    relativeIntensity = c.intensityPct,
                    normX = normPt.x,
                    normY = normPt.y
                )
            }
    }

    /**
     * Converts a traced curve's sampled `(wavenumber, yValue)` points into normalized absorption [0..100]
     * with 5th-percentile baseline subtraction — ready for Open Specy grid interpolation.
     */
    fun toNormalizedAbsorptionPoints(
        points: List<IrCurvePoint>,
        isTransmittance: Boolean,
        yMaxVal: Float
    ): List<Pair<Float, Double>> {
        if (points.size < 2) return emptyList()
        val rawAbs = DoubleArray(points.size) { i ->
            val y = points[i].yValue.toDouble()
            if (isTransmittance) (yMaxVal.toDouble() - y).coerceAtLeast(0.0) else y
        }
        val sorted = rawAbs.sorted()
        val p5 = sorted[((sorted.size - 1) * 0.05).toInt().coerceIn(0, sorted.lastIndex)]
        val shifted = DoubleArray(rawAbs.size) { (rawAbs[it] - p5).coerceAtLeast(0.0) }
        val peakMax = shifted.maxOrNull()?.coerceAtLeast(1e-6) ?: 1.0
        return points.indices.map { i ->
            points[i].wavenumber to ((shifted[i] / peakMax) * 100.0)
        }
    }

    private fun computeMonotoneTangents(d: DoubleArray, h: DoubleArray): DoubleArray {
        val n = d.size + 1
        val m = DoubleArray(n)
        m[0] = d[0]
        m[n - 1] = d[n - 2]

        for (i in 1 until n - 1) {
            if (d[i - 1] == 0.0 || d[i] == 0.0 || (d[i - 1] > 0) != (d[i] > 0)) {
                m[i] = 0.0
            } else {
                val w1 = 2.0 * h[i] + h[i - 1]
                val w2 = h[i] + 2.0 * h[i - 1]
                m[i] = (w1 + w2) / (w1 / d[i - 1] + w2 / d[i])
            }
        }

        // Fritsch–Carlson monotonicity clamp (zero ringing/overshoot)
        for (i in 0 until n - 1) {
            if (abs(d[i]) < 1e-12) {
                m[i] = 0.0
                m[i + 1] = 0.0
            } else {
                val alpha = m[i] / d[i]
                val beta = m[i + 1] / d[i]
                val sumSq = alpha * alpha + beta * beta
                if (sumSq > 9.0) {
                    val tau = 3.0 / kotlin.math.sqrt(sumSq)
                    m[i] = tau * alpha * d[i]
                    m[i + 1] = tau * beta * d[i]
                }
            }
        }
        return m
    }

    private fun rdpSimplifyWithCurvatureWeight(points: List<PlotPoint>, epsilon: Double): List<PlotPoint> {
        if (points.size <= 2) return points
        var maxWeightedDist = 0.0
        var splitIdx = 0
        val start = points.first()
        val end = points.last()

        for (i in 1 until points.lastIndex) {
            val baseDist = perpendicularDistance(points[i], start, end)
            val prevSlope = abs(points[i].ty - points[i - 1].ty) / max(abs(points[i].tx - points[i - 1].tx), 0.004)
            val nextSlope = abs(points[i + 1].ty - points[i].ty) / max(abs(points[i + 1].tx - points[i].tx), 0.004)
            val edgeChange = abs(nextSlope - prevSlope).coerceAtMost(6.0)
            // Boost local extrema (sharp IR dips/peaks) slightly more so they are always retained
            val isLocalExtremum = (points[i].ty <= points[i - 1].ty && points[i].ty <= points[i + 1].ty) ||
                (points[i].ty >= points[i - 1].ty && points[i].ty >= points[i + 1].ty)
            val extremumBoost = if (isLocalExtremum) 1.35 else 1.0
            val weightedDist = baseDist * (1.0 + edgeChange * 0.22) * extremumBoost
            if (weightedDist > maxWeightedDist) {
                maxWeightedDist = weightedDist
                splitIdx = i
            }
        }

        return if (maxWeightedDist > epsilon && splitIdx > 0) {
            val left = rdpSimplifyWithCurvatureWeight(points.subList(0, splitIdx + 1), epsilon)
            val right = rdpSimplifyWithCurvatureWeight(points.subList(splitIdx, points.size), epsilon)
            left.dropLast(1) + right
        } else {
            listOf(start, end)
        }
    }

    private fun perpendicularDistance(p: PlotPoint, a: PlotPoint, b: PlotPoint): Double {
        val dx = b.tx - a.tx
        val dy = b.ty - a.ty
        val lenSq = dx * dx + dy * dy
        if (lenSq < 1e-12) return hypot(p.tx - a.tx, p.ty - a.ty)
        val t = (((p.tx - a.tx) * dx + (p.ty - a.ty) * dy) / lenSq).coerceIn(0.0, 1.0)
        val px = a.tx + t * dx
        val py = a.ty + t * dy
        return hypot(p.tx - px, p.ty - py)
    }

    private fun interpolateLinearY(sorted: List<PlotPoint>, x: Double): Double {
        if (x <= sorted.first().tx) return sorted.first().ty
        if (x >= sorted.last().tx) return sorted.last().ty
        for (i in 0 until sorted.lastIndex) {
            val a = sorted[i]
            val b = sorted[i + 1]
            if (x in a.tx..b.tx) {
                val span = b.tx - a.tx
                if (span < 1e-9) return a.ty
                val f = (x - a.tx) / span
                return a.ty + f * (b.ty - a.ty)
            }
        }
        return sorted.last().ty
    }

    private fun projectOntoSegment(
        p: NormalizedPoint,
        a: NormalizedPoint,
        b: NormalizedPoint
    ): NormalizedPoint {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val lenSq = dx * dx + dy * dy
        if (lenSq < 1e-8f) return a
        val t = (((p.x - a.x) * dx + (p.y - a.y) * dy) / lenSq).coerceIn(0f, 1f)
        return NormalizedPoint(a.x + t * dx, a.y + t * dy)
    }
}
