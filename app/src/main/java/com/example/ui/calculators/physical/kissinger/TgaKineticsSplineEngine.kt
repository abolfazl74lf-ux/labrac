package com.example.ui.calculators.physical.kissinger

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Pure Kotlin stroke-simplification and Fritsch–Carlson monotone cubic Hermite spline engine
 * for the multi-rate TGA Digitizer inside Thermal Kinetics.
 *
 * Mirrors UV-Vis Analyzer's tracing standard:
 * - Projects freehand finger strokes into calibrated plot space [0, 1] x [0, 1].
 * - Sorts monotonically by ascending Temperature (X) and averages near-duplicate X bins.
 * - Simplifies via slope/curvature-weighted Ramer–Douglas–Peucker (RDP) into ~12–24 control nodes
 *   (denser around steep degradation shoulders, fewer on flat plateaus).
 * - Evaluates a Fritsch–Carlson monotone cubic Hermite spline (zero overshoot on plateaus).
 * - Samples ~200 smooth points in calibrated data space for α(T), OFW/KAS, and DTG Tp extraction.
 */
object TgaKineticsSplineEngine {

    private data class PlotPoint(val tx: Double, val ty: Double)

    private fun normToPlot(p: TgaNormPoint, cal: TgaCalibration2D): PlotPoint? {
        val ux = cal.xMax.x - cal.origin.x
        val uy = cal.xMax.y - cal.origin.y
        val vx = cal.yMax.x - cal.origin.x
        val vy = cal.yMax.y - cal.origin.y
        val det = ux * vy - uy * vx
        if (abs(det) < 1e-9) return null
        val dx = p.x - cal.origin.x
        val dy = p.y - cal.origin.y
        val tx = (dx * vy - dy * vx) / det
        val ty = (ux * dy - uy * dx) / det
        if (!tx.isFinite() || !ty.isFinite()) return null
        return PlotPoint(tx, ty)
    }

    private fun plotToNorm(pt: PlotPoint, cal: TgaCalibration2D): TgaNormPoint {
        val nx = cal.origin.x + pt.tx * (cal.xMax.x - cal.origin.x) + pt.ty * (cal.yMax.x - cal.origin.x)
        val ny = cal.origin.y + pt.tx * (cal.xMax.y - cal.origin.y) + pt.ty * (cal.yMax.y - cal.origin.y)
        return TgaNormPoint(nx.coerceIn(0.0, 1.0), ny.coerceIn(0.0, 1.0))
    }

    /**
     * Simplifies a raw freehand stroke into ~[targetMinNodes]..[targetMaxNodes] monotonically
     * ordered control nodes inside the calibrated plot rectangle [0, 1] x [0, 1].
     */
    fun simplifyAndResampleTrace(
        rawPoints: List<TgaNormPoint>,
        calibration: TgaCalibration2D,
        targetMinNodes: Int = 12,
        targetMaxNodes: Int = 24
    ): List<TgaNormPoint> {
        if (rawPoints.size < 2) return emptyList()

        // 1. Project & softly clamp into calibrated plot space [0, 1] x [0, 1]
        val clamped = rawPoints.mapNotNull { raw ->
            val p = normToPlot(raw, calibration) ?: return@mapNotNull null
            if (p.tx < -0.06 || p.tx > 1.06 || p.ty < -0.08 || p.ty > 1.08) null
            else PlotPoint(p.tx.coerceIn(0.0, 1.0), p.ty.coerceIn(0.0, 1.0))
        }
        if (clamped.size < 2) return emptyList()

        // 2. Sort monotonically by ascending Temperature (tx) and merge near-duplicate X bins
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

        // 3. Curvature/slope-weighted Ramer–Douglas–Peucker targeting [targetMinNodes, targetMaxNodes]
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

        // 4. Subdivide steep/long segments if sparse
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
     * Evaluates a smooth Fritsch–Carlson monotone cubic Hermite spline in normalized image space.
     * Guarantees zero overshoot or ringing on flat plateaus.
     */
    fun evaluateMonotoneCubicSpline(
        nodes: List<TgaNormPoint>,
        samplesPerSegment: Int = 18
    ): List<TgaNormPoint> {
        if (nodes.isEmpty()) return emptyList()
        if (nodes.size == 1) return listOf(nodes[0])
        if (nodes.size == 2) return listOf(nodes[0], nodes[1])

        val sorted = nodes.sortedBy { it.x }
        val deduped = ArrayList<TgaNormPoint>(sorted.size)
        var i = 0
        while (i < sorted.size) {
            val x0 = sorted[i].x
            var sumX = x0
            var sumY = sorted[i].y
            var count = 1
            var j = i + 1
            while (j < sorted.size && abs(sorted[j].x - x0) < 1e-5) {
                sumX += sorted[j].x
                sumY += sorted[j].y
                count++
                j++
            }
            deduped.add(TgaNormPoint(sumX / count, sumY / count))
            i = j
        }
        if (deduped.size < 3) return deduped

        val n = deduped.size
        val xs = DoubleArray(n) { deduped[it].x }
        val ys = DoubleArray(n) { deduped[it].y }
        val h = DoubleArray(n - 1) { k -> (xs[k + 1] - xs[k]).coerceAtLeast(1e-6) }
        val d = DoubleArray(n - 1) { k -> (ys[k + 1] - ys[k]) / h[k] }
        val m = computeMonotoneTangents(d, h)

        val stepsPerSeg = samplesPerSegment.coerceAtLeast(2)
        val result = ArrayList<TgaNormPoint>((n - 1) * stepsPerSeg + 1)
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
                result.add(TgaNormPoint(x.coerceIn(0.0, 1.0), y.coerceIn(0.0, 1.0)))
            }
        }
        return result
    }

    /**
     * Densely samples [targetPointCount] (~200) evenly spaced temperatures along the Fritsch–Carlson
     * monotone cubic Hermite spline in calibrated data space `(T, W)`.
     */
    fun sampleCalibratedCurve(
        points: List<TgaTracePoint>,
        calibration: TgaCalibration2D,
        targetPointCount: Int = 200
    ): List<Pair<Double, Double>> {
        if (points.size < 2 || targetPointCount < 2) return emptyList()
        val mapped = points
            .mapNotNull { calibration.normToData(it.nx, it.ny) }
            .sortedBy { it.first }
        if (mapped.size < 2) return emptyList()

        // Collapse duplicate temperatures by averaging weights
        val grouped = linkedMapOf<Double, MutableList<Double>>()
        for ((t, w) in mapped) {
            val key = t
            val existing = grouped[key]
            if (existing == null) grouped[key] = mutableListOf(w) else existing.add(w)
        }
        val clean = ArrayList<Pair<Double, Double>>(grouped.size)
        val sortedRaw = grouped.entries.map { it.key to it.value.average() }.sortedBy { it.first }
        var i = 0
        while (i < sortedRaw.size) {
            val t0 = sortedRaw[i].first
            var sumT = t0
            var sumW = sortedRaw[i].second
            var count = 1
            var j = i + 1
            while (j < sortedRaw.size && abs(sortedRaw[j].first - t0) < 1e-4) {
                sumT += sortedRaw[j].first
                sumW += sortedRaw[j].second
                count++
                j++
            }
            clean.add((sumT / count) to (sumW / count))
            i = j
        }
        if (clean.size < 3) return clean

        val tMin = clean.first().first
        val tMax = clean.last().first
        if (tMax - tMin <= 1e-6) return clean

        val n = clean.size
        val h = DoubleArray(n - 1) { k -> (clean[k + 1].first - clean[k].first).coerceAtLeast(1e-9) }
        val d = DoubleArray(n - 1) { k -> (clean[k + 1].second - clean[k].second) / h[k] }
        val m = computeMonotoneTangents(d, h)

        val out = ArrayList<Pair<Double, Double>>(targetPointCount)
        var seg = 0
        for (k in 0 until targetPointCount) {
            val x = tMin + (tMax - tMin) * (k.toDouble() / (targetPointCount - 1).toDouble())
            while (seg < n - 2 && x > clean[seg + 1].first) seg++
            val span = h[seg]
            val t = ((x - clean[seg].first) / span).coerceIn(0.0, 1.0)
            val t2 = t * t
            val t3 = t2 * t
            val h00 = 2.0 * t3 - 3.0 * t2 + 1.0
            val h10 = t3 - 2.0 * t2 + t
            val h01 = -2.0 * t3 + 3.0 * t2
            val h11 = t3 - t2
            val y = h00 * clean[seg].second + h10 * span * m[seg] + h01 * clean[seg + 1].second + h11 * span * m[seg + 1]
            if (x.isFinite() && y.isFinite()) {
                out.add(x to y)
            }
        }
        return out
    }

    /**
     * Checks if [tapNorm] lands close to a spline segment between two existing control nodes.
     * Returns the projected insertion point along the smooth spline if within [maxDistNorm], else null.
     */
    fun findCurveInsertionPoint(
        tapNorm: TgaNormPoint,
        nodes: List<TgaNormPoint>,
        maxDistNorm: Double = 0.045
    ): TgaNormPoint? {
        if (nodes.size < 2) return null
        val splinePts = evaluateMonotoneCubicSpline(nodes, samplesPerSegment = 14)
        if (splinePts.size < 2) return null

        var bestDist = maxDistNorm
        var bestPoint: TgaNormPoint? = null
        for (i in 0 until splinePts.lastIndex) {
            val a = splinePts[i]
            val b = splinePts[i + 1]
            val proj = projectOntoSegment(tapNorm, a, b)
            val dist = hypot(tapNorm.x - proj.x, tapNorm.y - proj.y)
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
            if (d[i - 1] == 0.0 || d[i] == 0.0 || (d[i - 1] > 0.0) != (d[i] > 0.0)) {
                m[i] = 0.0
            } else {
                val w1 = 2.0 * h[i] + h[i - 1]
                val w2 = h[i] + 2.0 * h[i - 1]
                m[i] = (w1 + w2) / (w1 / d[i - 1] + w2 / d[i])
            }
        }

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
        return hypot(p.tx - (a.tx + t * dx), p.ty - (a.ty + t * dy))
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

    private fun projectOntoSegment(p: TgaNormPoint, a: TgaNormPoint, b: TgaNormPoint): TgaNormPoint {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val lenSq = dx * dx + dy * dy
        if (lenSq < 1e-12) return a
        val t = (((p.x - a.x) * dx + (p.y - a.y) * dy) / lenSq).coerceIn(0.0, 1.0)
        return TgaNormPoint(a.x + t * dx, a.y + t * dy)
    }
}
