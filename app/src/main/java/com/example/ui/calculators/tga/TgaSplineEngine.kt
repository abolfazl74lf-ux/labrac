package com.example.ui.calculators.tga

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Pure Kotlin geometry, stroke simplification, and Fritsch–Carlson monotone cubic Hermite spline
 * engine for the TGA / DTG Digitizer.
 *
 * Matches UV-Vis Analyzer's tracing fidelity:
 * - Projects freehand finger strokes into calibrated plot space [0, 1] × [0, 1] (zero edge overshoot).
 * - Sorts monotonically by X (Temperature) and averages near-duplicate X buckets.
 * - Simplifies dense raw strokes using slope-weighted Ramer–Douglas–Peucker (RDP) into ~12–28
 *   control nodes, keeping denser nodes around steep degradation knees and fewer on flat plateaus.
 * - Evaluates a silky-smooth Fritsch–Carlson monotone cubic Hermite spline (zero ringing/overshoot).
 * - Supports tap-on-segment insertion projection for Adjust mode.
 */
object TgaSplineEngine {

    private data class PlotPoint(val tx: Double, val ty: Double)

    /** Converts normalized bitmap coords (u, v) into calibrated unit plot coords (tx, ty). */
    private fun normToPlot(p: TgaDtgNormPoint, cal: TgaDtgCalibration2D): PlotPoint? {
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
        if (!tx.isFinite() || !ty.isFinite()) return null
        return PlotPoint(tx, ty)
    }

    /** Converts calibrated unit plot coords (tx, ty) back to normalized bitmap coords (u, v). */
    private fun plotToNorm(pt: PlotPoint, cal: TgaDtgCalibration2D): TgaDtgNormPoint {
        val u = cal.origin.u + pt.tx.toFloat() * (cal.xMax.u - cal.origin.u) + pt.ty.toFloat() * (cal.yMax.u - cal.origin.u)
        val v = cal.origin.v + pt.tx.toFloat() * (cal.xMax.v - cal.origin.v) + pt.ty.toFloat() * (cal.yMax.v - cal.origin.v)
        return TgaDtgNormPoint(u.coerceIn(0f, 1f), v.coerceIn(0f, 1f))
    }

    /**
     * Converts a raw freehand stroke into ~[targetMinNodes]..[targetMaxNodes] monotonically ordered
     * normalized control nodes clamped strictly inside the calibrated plot rectangle [0, 1] × [0, 1].
     */
    fun simplifyAndResampleTrace(
        rawPoints: List<TgaDtgNormPoint>,
        calibration: TgaDtgCalibration2D,
        targetMinNodes: Int = 12,
        targetMaxNodes: Int = 28
    ): List<TgaDtgNormPoint> {
        if (rawPoints.size < 2) return emptyList()

        // 1. Project & softly clamp into calibrated plot space [0, 1] x [0, 1]
        // Prevents edge-tick overshoot like "-2–756 °C" while discarding far-outside accidental taps.
        val clamped = rawPoints.mapNotNull { raw ->
            val p = normToPlot(raw, calibration) ?: return@mapNotNull null
            if (p.tx < -0.06 || p.tx > 1.06 || p.ty < -0.08 || p.ty > 1.08) null
            else PlotPoint(p.tx.coerceIn(0.0, 1.0), p.ty.coerceIn(0.0, 1.0))
        }
        if (clamped.size < 2) return emptyList()

        // 2. Sort monotonically by tx (Temperature) and merge near-duplicate X buckets smoothly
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

        // 3. Curvature- & slope-aware Ramer–Douglas–Peucker targeting [targetMinNodes, targetMaxNodes]
        var simplified = rdpSimplifyWithSlopeWeight(merged, epsilon = 0.006)

        if (simplified.size > targetMaxNodes) {
            var low = 0.006
            var high = 0.30
            var best = simplified
            repeat(20) {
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

        // Prune lowest-error interior points if still above max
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

        // 4. If too sparse, subdivide segments with highest weighted curvature/arc-length
        val xSpan = merged.last().tx - merged.first().tx
        val desiredMin = if (xSpan >= 0.22) targetMinNodes else max(4, (xSpan / 0.03).toInt())
        while (mutableNodes.size < desiredMin) {
            var bestSeg = -1
            var bestScore = -1.0
            for (k in 0 until mutableNodes.lastIndex) {
                val a = mutableNodes[k]
                val b = mutableNodes[k + 1]
                val dx = b.tx - a.tx
                if (dx < 0.018) continue
                val dy = abs(b.ty - a.ty)
                val arcLen = hypot(dx, dy)
                // Weight steep degradation drops higher so knees stay tightly captured
                val slopeBoost = 1.0 + (dy / max(dx, 0.01)).coerceAtMost(3.5) * 0.32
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
            .map { pt -> plotToNorm(pt, calibration) }
    }

    /**
     * Converts simplified normalized nodes into calibrated [TgaDtgPoint] entries, clamping
     * temperature and displayed Y strictly inside the calibrated plot bounds when within tolerance.
     */
    fun nodesToCalibratedPoints(
        nodes: List<TgaDtgNormPoint>,
        calibration: TgaDtgCalibration2D,
        yUnit: TgaDtgYUnit,
        initialMassMg: Double
    ): List<TgaDtgPoint> {
        val m0 = initialMassMg.coerceAtLeast(0.0001)
        val tLow = minOf(calibration.tMinC, calibration.tMaxC)
        val tHigh = maxOf(calibration.tMinC, calibration.tMaxC)
        val yLow = minOf(calibration.yMin, calibration.yMaxVal)
        val yHigh = maxOf(calibration.yMin, calibration.yMaxVal)

        return nodes.mapNotNull { norm ->
            val data = calibration.normToData(norm.u, norm.v) ?: return@mapNotNull null
            val tClamped = data.first.coerceIn(tLow, tHigh)
            val yClamped = data.second.coerceIn(yLow, yHigh)
            val weightPct = when (yUnit) {
                TgaDtgYUnit.WEIGHT_PCT -> yClamped
                TgaDtgYUnit.MASS_MG -> (yClamped / m0) * 100.0
            }.coerceIn(0.0, 130.0)
            val clampedNorm = calibration.dataToNorm(tClamped, yClamped) ?: norm
            TgaDtgPoint(
                temperatureC = tClamped,
                weightPct = weightPct,
                normU = clampedNorm.u.coerceIn(0f, 1f),
                normV = clampedNorm.v.coerceIn(0f, 1f)
            )
        }.sortedBy { it.temperatureC }
    }

    /**
     * Evaluates a smooth Fritsch–Carlson monotone cubic Hermite spline passing through normalized
     * canvas points [nodes]. Guarantees zero overshoot/ringing on flat TGA plateaus.
     */
    fun evaluateMonotoneCubicSpline(
        nodes: List<TgaDtgNormPoint>,
        samplesPerSegment: Int = 18
    ): List<TgaDtgNormPoint> {
        if (nodes.isEmpty()) return emptyList()
        if (nodes.size == 1) return listOf(nodes[0])
        if (nodes.size == 2) return listOf(nodes[0], nodes[1])

        // Deduplicate identical u values while keeping sorted X order
        val sorted = nodes.sortedBy { it.u }
        val deduped = ArrayList<TgaDtgNormPoint>(sorted.size)
        var i = 0
        while (i < sorted.size) {
            val u0 = sorted[i].u
            var sumU = u0.toDouble()
            var sumV = sorted[i].v.toDouble()
            var count = 1
            var j = i + 1
            while (j < sorted.size && abs(sorted[j].u - u0) < 1e-5f) {
                sumU += sorted[j].u
                sumV += sorted[j].v
                count++
                j++
            }
            deduped.add(TgaDtgNormPoint((sumU / count).toFloat(), (sumV / count).toFloat()))
            i = j
        }
        if (deduped.size < 3) return deduped

        val n = deduped.size
        val xs = DoubleArray(n) { deduped[it].u.toDouble() }
        val ys = DoubleArray(n) { deduped[it].v.toDouble() }
        val h = DoubleArray(n - 1) { k -> (xs[k + 1] - xs[k]).coerceAtLeast(1e-6) }
        val d = DoubleArray(n - 1) { k -> (ys[k + 1] - ys[k]) / h[k] }
        val m = computeMonotoneTangents(d, h)

        val stepsPerSeg = samplesPerSegment.coerceAtLeast(2)
        val result = ArrayList<TgaDtgNormPoint>((n - 1) * stepsPerSeg + 1)
        for (k in 0 until n - 1) {
            val steps = if (k == n - 2) stepsPerSeg else stepsPerSeg - 1
            for (s in 0..steps) {
                val t = s.toDouble() / stepsPerSeg.toDouble()
                val t2 = t * t
                val t3 = t2 * t
                val h00 = 2.0 * t3 - 3.0 * t2 + 1.0
                val h10 = t3 - 2.0 * t2 + t
                val h01 = -2.0 * t3 + 3.0 * t2
                val h11 = t3 - t2

                val x = xs[k] + t * h[k]
                val y = h00 * ys[k] + h10 * h[k] * m[k] + h01 * ys[k + 1] + h11 * h[k] * m[k + 1]
                result.add(TgaDtgNormPoint(x.toFloat().coerceIn(0f, 1f), y.toFloat().coerceIn(0f, 1f)))
            }
        }
        return result
    }

    /**
     * Evaluates a smooth Fritsch–Carlson monotone cubic Hermite spline in data space `(T, W%)`
     * at the exact sorted query temperatures in [gridT]. Guarantees zero overshoot on flat plateaus.
     */
    fun evaluateMonotoneCubicAtX(
        pts: List<Pair<Double, Double>>,
        gridT: DoubleArray
    ): DoubleArray {
        val n = pts.size
        val out = DoubleArray(gridT.size)
        if (n == 0) return out
        if (n < 3) {
            for (k in gridT.indices) {
                out[k] = linearInterpolateData(pts, gridT[k])
            }
            return out
        }

        val h = DoubleArray(n - 1) { i -> (pts[i + 1].first - pts[i].first).coerceAtLeast(1e-9) }
        val d = DoubleArray(n - 1) { i -> (pts[i + 1].second - pts[i].second) / h[i] }
        val m = computeMonotoneTangents(d, h)

        var seg = 0
        for (k in gridT.indices) {
            val x = gridT[k]
            while (seg < n - 2 && x > pts[seg + 1].first) seg++
            val span = h[seg]
            val t = ((x - pts[seg].first) / span).coerceIn(0.0, 1.0)
            val t2 = t * t
            val t3 = t2 * t
            val h00 = 2.0 * t3 - 3.0 * t2 + 1.0
            val h10 = t3 - 2.0 * t2 + t
            val h01 = -2.0 * t3 + 3.0 * t2
            val h11 = t3 - t2
            val y = h00 * pts[seg].second + h10 * span * m[seg] + h01 * pts[seg + 1].second + h11 * span * m[seg + 1]
            out[k] = if (y.isFinite()) y else linearInterpolateData(pts, x)
        }
        return out
    }

    /**
     * Checks if [tapNorm] lands close to a spline segment between two existing control nodes.
     * Returns the projected insertion point along the smooth spline if within [maxDistNorm], else null.
     */
    fun findCurveInsertionPoint(
        tapNorm: TgaDtgNormPoint,
        nodes: List<TgaDtgNormPoint>,
        maxDistNorm: Float = 0.045f
    ): TgaDtgNormPoint? {
        if (nodes.size < 2) return null
        val splinePts = evaluateMonotoneCubicSpline(nodes, samplesPerSegment = 14)
        if (splinePts.size < 2) return null

        var bestDist = maxDistNorm
        var bestPoint: TgaDtgNormPoint? = null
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

    /**
     * Computes Fritsch–Butland weighted harmonic tangents followed by Fritsch–Carlson monotonicity
     * enforcement (α² + β² ≤ 9) so plateaus remain perfectly flat with zero overshoot/ringing.
     */
    internal fun computeMonotoneTangents(d: DoubleArray, h: DoubleArray): DoubleArray {
        val n = d.size + 1
        val m = DoubleArray(n)
        m[0] = d[0]
        m[n - 1] = d[n - 2]

        for (i in 1 until n - 1) {
            if (d[i - 1] == 0.0 || d[i] == 0.0 || (d[i - 1] > 0.0) != (d[i] > 0.0)) {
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
                    val tau = 3.0 / sqrt(sumSq)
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
            val edgeChange = abs(nextSlope - prevSlope).coerceAtMost(4.5)
            val weightedDist = baseDist * (1.0 + edgeChange * 0.22)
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

    private fun linearInterpolateData(pts: List<Pair<Double, Double>>, x: Double): Double {
        if (x <= pts.first().first) return pts.first().second
        if (x >= pts.last().first) return pts.last().second
        for (i in 0 until pts.lastIndex) {
            val a = pts[i]
            val b = pts[i + 1]
            if (x in a.first..b.first) {
                val h = b.first - a.first
                if (h <= 1e-9) return a.second
                val f = (x - a.first) / h
                return a.second + f * (b.second - a.second)
            }
        }
        return pts.last().second
    }

    private fun projectOntoSegment(
        p: TgaDtgNormPoint,
        a: TgaDtgNormPoint,
        b: TgaDtgNormPoint
    ): TgaDtgNormPoint {
        val dx = b.u - a.u
        val dy = b.v - a.v
        val lenSq = dx * dx + dy * dy
        if (lenSq < 1e-8f) return a
        val t = (((p.u - a.u) * dx + (p.v - a.v) * dy) / lenSq).coerceIn(0f, 1f)
        return TgaDtgNormPoint(a.u + t * dx, a.v + t * dy)
    }
}
