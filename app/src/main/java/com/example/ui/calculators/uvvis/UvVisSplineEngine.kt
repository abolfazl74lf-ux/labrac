package com.example.ui.calculators.uvvis

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Pure Kotlin geometry & interpolation engine for Step 2 of UV-Vis Band Gap:
 * - Clamps & sorts freehand finger traces monotonically along the calibrated X-axis.
 * - Simplifies traces with curvature-aware Ramer–Douglas–Peucker (RDP) into ~12–18 control nodes,
 *   retaining denser nodes along steep absorption edges.
 * - Fits a Fritsch–Carlson monotone cubic Hermite spline (zero overshoot/ringing).
 * - Densely samples ~160–200 calibrated (wavelengthNm, yValue) pairs for Step 3 Tauc analysis.
 */
object UvVisSplineEngine {

    private data class PlotPoint(val tx: Double, val ty: Double)

    /** Converts normalized bitmap coords (u, v) into calibrated unit plot coords (tx, ty) where (0,0)=Origin, (1,0)=X-Max, (0,1)=Y-Max. */
    private fun normToPlot(p: UvVisNormalizedPoint, cal: UvVisCalibration2D): PlotPoint? {
        val ux = (cal.xMax.u - cal.origin.u).toDouble()
        val uy = (cal.xMax.v - cal.origin.v).toDouble()
        val vx = (cal.yMax.u - cal.origin.u).toDouble()
        val vy = (cal.yMax.v - cal.origin.v).toDouble()
        val det = ux * vy - uy * vx
        if (abs(det) < 1e-7) return null

        val dx = p.u.toDouble() - cal.origin.u.toDouble()
        val dy = p.v.toDouble() - cal.origin.v.toDouble()
        val tx = (dx * vy - dy * vx) / det
        val ty = (ux * dy - uy * dx) / det
        return PlotPoint(tx, ty)
    }

    /** Converts calibrated unit plot coords (tx, ty) back to normalized bitmap coords (u, v). */
    private fun plotToNorm(pt: PlotPoint, cal: UvVisCalibration2D): UvVisNormalizedPoint {
        val u = cal.origin.u + pt.tx.toFloat() * (cal.xMax.u - cal.origin.u) + pt.ty.toFloat() * (cal.yMax.u - cal.origin.u)
        val v = cal.origin.v + pt.tx.toFloat() * (cal.xMax.v - cal.origin.v) + pt.ty.toFloat() * (cal.yMax.v - cal.origin.v)
        return UvVisNormalizedPoint(u.coerceIn(0f, 1f), v.coerceIn(0f, 1f))
    }

    /**
     * Converts a raw freehand stroke into ~[targetMinNodes]..[targetMaxNodes] monotonically ordered
     * [UvVisControlNode] points inside the calibrated plot rectangle.
     */
    fun simplifyAndResampleTrace(
        rawPoints: List<UvVisNormalizedPoint>,
        calibration: UvVisCalibration2D,
        targetMinNodes: Int = 12,
        targetMaxNodes: Int = 18
    ): List<UvVisControlNode> {
        if (rawPoints.size < 2) return emptyList()

        // 1. Project & clamp into calibrated plot space [0, 1] x [0, 1]
        val clamped = rawPoints.mapNotNull { raw ->
            val p = normToPlot(raw, calibration) ?: return@mapNotNull null
            if (p.tx < -0.05 || p.tx > 1.05 || p.ty < -0.08 || p.ty > 1.08) null
            else PlotPoint(p.tx.coerceIn(0.0, 1.0), p.ty.coerceIn(0.0, 1.0))
        }
        if (clamped.size < 2) return emptyList()

        // 2. Sort monotonically by tx and merge duplicate/near-duplicate X buckets smoothly
        val sorted = clamped.sortedBy { it.tx }
        val merged = mutableListOf<PlotPoint>()
        val binWidth = 0.004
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

        // 3. Curvature-aware Ramer–Douglas–Peucker targeting [targetMinNodes, targetMaxNodes]
        var simplified = rdpSimplifyWithSlopeWeight(merged, epsilon = 0.008)

        if (simplified.size > targetMaxNodes) {
            var low = 0.008
            var high = 0.25
            var best = simplified
            repeat(18) {
                val mid = (low + high) / 2.0
                val candidate = rdpSimplifyWithSlopeWeight(merged, epsilon = mid)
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

        // 4. If too sparse, subdivide the highest-weighted segment (favoring steep edges & wide gaps)
        val xSpan = merged.last().tx - merged.first().tx
        val desiredMin = if (xSpan >= 0.22) targetMinNodes else max(4, (xSpan / 0.03).toInt())
        while (mutableNodes.size < desiredMin) {
            var bestSeg = -1
            var bestScore = -1.0
            for (k in 0 until mutableNodes.lastIndex) {
                val a = mutableNodes[k]
                val b = mutableNodes[k + 1]
                val dx = b.tx - a.tx
                if (dx < 0.02) continue
                val dy = abs(b.ty - a.ty)
                val arcLen = hypot(dx, dy)
                // Weight steep absorption edges ~1.6× higher so sharp drops stay tightly captured
                val slopeBoost = 1.0 + (dy / max(dx, 0.01)).coerceAtMost(3.0) * 0.25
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

        // Guarantee monotonic strictly increasing X spacing and map back to normalized image coords
        return mutableNodes
            .sortedBy { it.tx }
            .map { pt -> UvVisControlNode(point = plotToNorm(pt, calibration)) }
    }

    /**
     * Evaluates a smooth Fritsch–Carlson monotone cubic Hermite spline passing through [nodes].
     * Guarantees zero overshoot/ringing on sharp absorption edges and flat baselines.
     */
    fun evaluateMonotoneCubicSpline(
        nodes: List<UvVisControlNode>,
        samplesPerSegment: Int = 16
    ): List<UvVisNormalizedPoint> {
        if (nodes.isEmpty()) return emptyList()
        if (nodes.size == 1) return listOf(nodes[0].point)
        if (nodes.size == 2) return listOf(nodes[0].point, nodes[1].point)

        val sorted = nodes.map { it.point }.sortedBy { it.u }
        val n = sorted.size
        val xs = DoubleArray(n) { sorted[it].u.toDouble() }
        val ys = DoubleArray(n) { sorted[it].v.toDouble() }

        val h = DoubleArray(n - 1) { i -> (xs[i + 1] - xs[i]).coerceAtLeast(1e-6) }
        val d = DoubleArray(n - 1) { i -> (ys[i + 1] - ys[i]) / h[i] }
        val m = computeMonotoneTangents(d, h)

        val result = ArrayList<UvVisNormalizedPoint>((n - 1) * samplesPerSegment + 1)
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
                result.add(UvVisNormalizedPoint(x.toFloat().coerceIn(0f, 1f), y.toFloat().coerceIn(0f, 1f)))
            }
        }
        return result
    }

    /**
     * Densely samples the refined monotone cubic spline into [targetPointCount] (~160–200)
     * evenly spaced wavelength points and converts each using [calibration] into physical
     * `(wavelengthNm, yValue)` pairs ready for Step 3's Tauc calculation.
     */
    fun sampleCalibratedCurve(
        nodes: List<UvVisControlNode>,
        calibration: UvVisCalibration2D,
        targetPointCount: Int = 180
    ): List<UvVisDataPoint> {
        if (nodes.size < 2 || targetPointCount < 2) return emptyList()

        val plotPts = nodes.mapNotNull { normToPlot(it.point, calibration) }.sortedBy { it.tx }
        if (plotPts.size < 2) return emptyList()

        val n = plotPts.size
        val xs = DoubleArray(n) { plotPts[it].tx }
        val ys = DoubleArray(n) { plotPts[it].ty }
        val h = DoubleArray(n - 1) { i -> (xs[i + 1] - xs[i]).coerceAtLeast(1e-6) }
        val d = DoubleArray(n - 1) { i -> (ys[i + 1] - ys[i]) / h[i] }
        val m = computeMonotoneTangents(d, h)

        val xMin = xs.first()
        val xMax = xs.last()
        if (xMax - xMin < 1e-6) return emptyList()

        val lambdaSpan = calibration.lambdaMaxNm - calibration.lambdaMinNm
        val ySpan = calibration.yMaxVal - calibration.yMin

        val output = ArrayList<UvVisDataPoint>(targetPointCount)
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

            val ty = h00 * ys[seg] + h10 * h[seg] * m[seg] + h01 * ys[seg + 1] + h11 * h[seg] * m[seg + 1]
            val lambda = calibration.lambdaMinNm + tx * lambdaSpan
            val yVal = calibration.yMin + ty * ySpan
            output.add(UvVisDataPoint(wavelengthNm = lambda, yValue = yVal))
        }
        return output
    }

    /**
     * Checks if [tapNorm] lands close to a spline segment between two existing control nodes.
     * Returns the projected insertion point on the curve if within [maxDistNorm], else null.
     */
    fun findCurveInsertionPoint(
        tapNorm: UvVisNormalizedPoint,
        nodes: List<UvVisControlNode>,
        maxDistNorm: Float = 0.045f
    ): UvVisNormalizedPoint? {
        if (nodes.size < 2) return null
        val splinePts = evaluateMonotoneCubicSpline(nodes, samplesPerSegment = 14)
        if (splinePts.size < 2) return null

        var bestDist = maxDistNorm
        var bestPoint: UvVisNormalizedPoint? = null
        for (i in 0 until splinePts.lastIndex) {
            val a = splinePts[i]
            val b = splinePts[i + 1]
            val proj = projectOntoSegment(tapNorm, a, b)
            val dist = hypot((tapNorm.u - proj.u).toDouble(), (tapNorm.v - proj.v).toDouble()).toFloat()
            if (dist < bestDist) {
                bestDist = dist
                bestPoint = proj
            }
        }
        return bestPoint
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
                // Weighted harmonic mean (Fritsch–Butland)
                val w1 = 2.0 * h[i] + h[i - 1]
                val w2 = h[i] + 2.0 * h[i - 1]
                m[i] = (w1 + w2) / (w1 / d[i - 1] + w2 / d[i])
            }
        }

        // Enforce Fritsch–Carlson monotonicity constraint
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

    private fun rdpSimplifyWithSlopeWeight(points: List<PlotPoint>, epsilon: Double): List<PlotPoint> {
        if (points.size <= 2) return points
        var maxWeightedDist = 0.0
        var splitIdx = 0
        val start = points.first()
        val end = points.last()

        for (i in 1 until points.lastIndex) {
            val baseDist = perpendicularDistance(points[i], start, end)
            val prevSlope = abs(points[i].ty - points[i - 1].ty) / max(abs(points[i].tx - points[i - 1].tx), 0.005)
            val nextSlope = abs(points[i + 1].ty - points[i].ty) / max(abs(points[i + 1].tx - points[i].tx), 0.005)
            val edgeChange = abs(nextSlope - prevSlope).coerceAtMost(4.0)
            val weightedDist = baseDist * (1.0 + edgeChange * 0.15)
            if (weightedDist > maxWeightedDist) {
                maxWeightedDist = weightedDist
                splitIdx = i
            }
        }

        return if (maxWeightedDist > epsilon && splitIdx > 0) {
            val left = rdpSimplifyWithSlopeWeight(points.subList(0, splitIdx + 1), epsilon)
            val right = rdpSimplifyWithSlopeWeight(points.subList(splitIdx, points.size), epsilon)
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
        p: UvVisNormalizedPoint,
        a: UvVisNormalizedPoint,
        b: UvVisNormalizedPoint
    ): UvVisNormalizedPoint {
        val dx = b.u - a.u
        val dy = b.v - a.v
        val lenSq = dx * dx + dy * dy
        if (lenSq < 1e-8f) return a
        val t = (((p.u - a.u) * dx + (p.v - a.v) * dy) / lenSq).coerceIn(0f, 1f)
        return UvVisNormalizedPoint(a.u + t * dx, a.v + t * dy)
    }
}
