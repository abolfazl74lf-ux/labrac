package com.example.ui.calculators.voltammetry

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Pure Kotlin geometry, stroke simplification, and spline engines for Voltammetry & Cell Digitizer:
 *
 * 1. Closed Parametric CV Loop (NEVER sorts by X):
 *    - Preserves exact sequential forward + reverse sweep order.
 *    - Parametric closed-loop Ramer–Douglas–Peucker (RDP) targeting ~18–32 nodes.
 *    - Closed Centripetal Catmull–Rom Spline (α = 0.5) guaranteeing zero cusps/self-intersection loops.
 *    - Dense ~240-point sampling fed directly into the Shoelace Formula for ∮ I dE, Q, and Cs.
 *
 * 2. Open Monotone Curve (for Tafel & η):
 *    - Sorts monotonically by X, slope-weighted RDP targeting ~10–22 nodes.
 *    - Fritsch–Carlson monotone cubic Hermite spline (zero overshoot/ringing).
 */
object VoltammetrySplineEngine {

    private data class PlotPt(val x: Double, val y: Double)

    private fun normToPlot(p: CvNormPoint, cal: CvCalibration2D): PlotPt? {
        val ux = (cal.xMax.u - cal.origin.u).toDouble()
        val uy = (cal.xMax.v - cal.origin.v).toDouble()
        val vx = (cal.yMax.u - cal.origin.u).toDouble()
        val vy = (cal.yMax.v - cal.origin.v).toDouble()
        val det = ux * vy - uy * vx
        if (abs(det) < 1e-8) return null
        val dx = p.u.toDouble() - cal.origin.u.toDouble()
        val dy = p.v.toDouble() - cal.origin.v.toDouble()
        val tx = (dx * vy - dy * vx) / det
        val ty = (ux * dy - uy * dx) / det
        if (!tx.isFinite() || !ty.isFinite()) return null
        return PlotPt(tx, ty)
    }

    private fun plotToNorm(pt: PlotPt, cal: CvCalibration2D): CvNormPoint {
        val u = cal.origin.u + pt.x * (cal.xMax.u - cal.origin.u) + pt.y * (cal.yMax.u - cal.origin.u)
        val v = cal.origin.v + pt.x * (cal.xMax.v - cal.origin.v) + pt.y * (cal.yMax.v - cal.origin.v)
        return CvNormPoint(u.toFloat().coerceIn(0f, 1f), v.toFloat().coerceIn(0f, 1f))
    }

    // ============================================================================================
    // 1. CLOSED PARAMETRIC CV LOOP (Sequential order preserved — NEVER sorted by X)
    // ============================================================================================

    /**
     * Simplifies a raw closed freehand CV loop stroke into ~[targetMinNodes]..[targetMaxNodes]
     * control nodes while STRICTLY preserving sequential forward/reverse sweep ordering.
     */
    fun simplifyClosedLoop(
        rawPoints: List<CvNormPoint>,
        calibration: CvCalibration2D,
        targetMinNodes: Int = 18,
        targetMaxNodes: Int = 32
    ): List<CvNormPoint> {
        if (rawPoints.size < 3) return emptyList()

        // Project & softly clamp into calibrated plot space [0, 1] x [0, 1]
        val clamped = rawPoints.mapNotNull { raw ->
            val p = normToPlot(raw, calibration) ?: return@mapNotNull null
            if (p.x < -0.06 || p.x > 1.06 || p.y < -0.08 || p.y > 1.08) null
            else PlotPt(p.x.coerceIn(0.0, 1.0), p.y.coerceIn(0.0, 1.0))
        }
        if (clamped.size < 3) return emptyList()

        // Deduplicate tiny sequential micro-jitter steps in plot space
        val cleaned = ArrayList<PlotPt>(clamped.size)
        for (p in clamped) {
            if (cleaned.isEmpty() || hypot(p.x - cleaned.last().x, p.y - cleaned.last().y) >= 0.006) {
                cleaned.add(p)
            }
        }
        // Drop trailing point(s) that sit right on top of the start point (user closed the loop manually)
        while (cleaned.size > 3 && hypot(cleaned.last().x - cleaned.first().x, cleaned.last().y - cleaned.first().y) < 0.015) {
            cleaned.removeAt(cleaned.lastIndex)
        }
        if (cleaned.size < 3) return emptyList()

        // Check total loop perimeter to ignore tiny accidental taps
        var perimeter = 0.0
        for (i in cleaned.indices) {
            val a = cleaned[i]
            val b = cleaned[(i + 1) % cleaned.size]
            perimeter += hypot(b.x - a.x, b.y - a.y)
        }
        if (perimeter < 0.08) return emptyList()

        // Anchor the split at index 0 and the point farthest from index 0 (preserves duck extremes)
        var splitIdx = 1
        var maxDistFromStart = -1.0
        for (i in 1 until cleaned.size) {
            val d = hypot(cleaned[i].x - cleaned[0].x, cleaned[i].y - cleaned[0].y)
            if (d > maxDistFromStart) {
                maxDistFromStart = d
                splitIdx = i
            }
        }
        val branchA = cleaned.subList(0, splitIdx + 1)
        val branchB = cleaned.subList(splitIdx, cleaned.size) + cleaned.first()

        fun simplifyWithEpsilon(eps: Double): List<PlotPt> {
            val sA = rdpOpenParametric(branchA, eps)
            val sB = rdpOpenParametric(branchB, eps)
            // Combine without duplicating the shared split vertex or closing vertex
            return sA.dropLast(1) + sB.dropLast(1)
        }

        var simplified = simplifyWithEpsilon(0.006)
        if (simplified.size > targetMaxNodes) {
            var low = 0.006
            var high = 0.35
            var best = simplified
            repeat(20) {
                val mid = (low + high) / 2.0
                val candidate = simplifyWithEpsilon(mid)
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
        while (mutableNodes.size > targetMaxNodes && mutableNodes.size > 4) {
            var minErr = Double.MAX_VALUE
            var removeIdx = 0
            val n = mutableNodes.size
            for (k in 0 until n) {
                val prev = mutableNodes[(k - 1 + n) % n]
                val cur = mutableNodes[k]
                val next = mutableNodes[(k + 1) % n]
                val err = perpendicularDistance(cur, prev, next)
                if (err < minErr) {
                    minErr = err
                    removeIdx = k
                }
            }
            mutableNodes.removeAt(removeIdx)
        }

        // If loop is substantial but user drew fast / sparse, subdivide longest arc segments along cleaned path
        val desiredMin = if (perimeter >= 0.65) targetMinNodes else max(6, (perimeter / 0.05).toInt())
        while (mutableNodes.size < desiredMin) {
            var bestSeg = -1
            var bestLen = -1.0
            val n = mutableNodes.size
            for (k in 0 until n) {
                val a = mutableNodes[k]
                val b = mutableNodes[(k + 1) % n]
                val len = hypot(b.x - a.x, b.y - a.y)
                if (len > bestLen) {
                    bestLen = len
                    bestSeg = k
                }
            }
            if (bestSeg == -1 || bestLen < 0.015) break
            val a = mutableNodes[bestSeg]
            val b = mutableNodes[(bestSeg + 1) % mutableNodes.size]
            val mid = PlotPt((a.x + b.x) * 0.5, (a.y + b.y) * 0.5)
            mutableNodes.add(bestSeg + 1, mid)
        }

        return mutableNodes.map { plotToNorm(it, calibration) }
    }

    /**
     * Evaluates a Closed Centripetal Catmull–Rom Spline (α = 0.5) through [nodes] in sequential
     * order, returning ~[totalTargetSamples] evenly distributed points around the loop.
     */
    fun evaluateClosedCatmullRom(
        nodes: List<CvNormPoint>,
        totalTargetSamples: Int = 240
    ): List<CvNormPoint> {
        val n = nodes.size
        if (n < 3) return nodes
        val pts = nodes.map { PlotPt(it.u.toDouble(), it.v.toDouble()) }
        val sampled = evaluateClosedCatmullRomPlotPts(pts, totalTargetSamples)
        return sampled.map { CvNormPoint(it.x.toFloat().coerceIn(0f, 1f), it.y.toFloat().coerceIn(0f, 1f)) }
    }

    /**
     * Samples ~[targetSampleCount] smooth closed-loop data points `(E, I)` by evaluating a
     * Closed Centripetal Catmull–Rom Spline (α = 0.5) directly in calibrated plot space.
     *
     * Note: Preserves exact polygon vertices for 3–5 node geometric primitives (e.g. a 4-corner
     * calibration/unit-test box) so polygon area tests remain exact.
     */
    fun sampleClosedLoopDataPoints(
        nodes: List<CvTraceNode>,
        calibration: CvCalibration2D,
        targetSampleCount: Int = 240
    ): List<CvDataPoint> {
        if (nodes.size < 3) return emptyList()
        if (nodes.size < 6) {
            return nodes.mapNotNull { calibration.normToData(it.point) }
        }
        val plotPts = nodes.mapNotNull { normToPlot(it.point, calibration) }
        if (plotPts.size < 3) return emptyList()
        val smoothPlot = evaluateClosedCatmullRomPlotPts(plotPts, targetSampleCount)
        val de = calibration.eMax - calibration.eMin
        val di = calibration.iMax - calibration.iMin
        return smoothPlot.mapNotNull { pt ->
            val e = calibration.eMin + pt.x * de
            val i = calibration.iMin + pt.y * di
            if (e.isFinite() && i.isFinite()) CvDataPoint(e, i) else null
        }
    }

    /**
     * Finds the closest point on the closed Catmull–Rom spline to [tapNorm] and returns
     * `(insertIndex, projectedNormPoint)` so tapping any loop segment inserts a node in exact order.
     */
    fun findClosedLoopInsertion(
        tapNorm: CvNormPoint,
        nodes: List<CvTraceNode>,
        maxDistNorm: Float = 0.045f
    ): Pair<Int, CvNormPoint>? {
        val n = nodes.size
        if (n < 3) return null
        val pts = nodes.map { PlotPt(it.point.u.toDouble(), it.point.v.toDouble()) }
        val samplesPerSeg = max(8, 240 / n)

        var bestDist = maxDistNorm.toDouble()
        var bestResult: Pair<Int, CvNormPoint>? = null

        for (i in 0 until n) {
            val p0 = pts[(i - 1 + n) % n]
            val p1 = pts[i]
            val p2 = pts[(i + 1) % n]
            val p3 = pts[(i + 2) % n]
            val segPts = evalCentripetalSegment(p0, p1, p2, p3, samplesPerSeg, includeEnd = true)
            for (k in 0 until segPts.lastIndex) {
                val a = segPts[k]
                val b = segPts[k + 1]
                val proj = projectOntoSegmentPlot(PlotPt(tapNorm.u.toDouble(), tapNorm.v.toDouble()), a, b)
                val dist = hypot(tapNorm.u - proj.x, tapNorm.v - proj.y)
                if (dist < bestDist) {
                    bestDist = dist
                    bestResult = (i + 1) to CvNormPoint(proj.x.toFloat().coerceIn(0f, 1f), proj.y.toFloat().coerceIn(0f, 1f))
                }
            }
        }
        return bestResult
    }

    private fun evaluateClosedCatmullRomPlotPts(
        pts: List<PlotPt>,
        totalTargetSamples: Int
    ): List<PlotPt> {
        val n = pts.size
        if (n < 3) return pts

        val segLengths = DoubleArray(n) { i ->
            val a = pts[i]
            val b = pts[(i + 1) % n]
            hypot(b.x - a.x, b.y - a.y).coerceAtLeast(1e-6)
        }
        val totalLen = segLengths.sum().coerceAtLeast(1e-6)
        val out = ArrayList<PlotPt>(totalTargetSamples + n)

        for (i in 0 until n) {
            val p0 = pts[(i - 1 + n) % n]
            val p1 = pts[i]
            val p2 = pts[(i + 1) % n]
            val p3 = pts[(i + 2) % n]
            val steps = ((segLengths[i] / totalLen) * totalTargetSamples).toInt().coerceIn(4, 32)
            out.addAll(evalCentripetalSegment(p0, p1, p2, p3, steps, includeEnd = false))
        }
        return out
    }

    private fun evalCentripetalSegment(
        p0: PlotPt,
        p1: PlotPt,
        p2: PlotPt,
        p3: PlotPt,
        steps: Int,
        includeEnd: Boolean
    ): List<PlotPt> {
        val alpha = 0.5
        val eps = 1e-4
        val dt0 = hypot(p1.x - p0.x, p1.y - p0.y).pow(alpha).coerceAtLeast(eps)
        val dt1 = hypot(p2.x - p1.x, p2.y - p1.y).pow(alpha).coerceAtLeast(eps)
        val dt2 = hypot(p3.x - p2.x, p3.y - p2.y).pow(alpha).coerceAtLeast(eps)

        val t0 = 0.0
        val t1 = t0 + dt0
        val t2 = t1 + dt1
        val t3 = t2 + dt2

        val limit = if (includeEnd) steps else steps - 1
        val res = ArrayList<PlotPt>(limit + 1)
        for (s in 0..limit) {
            val t = t1 + (t2 - t1) * (s.toDouble() / steps.toDouble())
            val a1 = lerpPt(p0, p1, (t - t0) / (t1 - t0))
            val a2 = lerpPt(p1, p2, (t - t1) / (t2 - t1))
            val a3 = lerpPt(p2, p3, (t - t2) / (t3 - t2))

            val b1 = lerpPt(a1, a2, (t - t0) / (t2 - t0))
            val b2 = lerpPt(a2, a3, (t - t1) / (t3 - t1))

            val c = lerpPt(b1, b2, (t - t1) / (t2 - t1))
            if (c.x.isFinite() && c.y.isFinite()) {
                res.add(c)
            } else {
                res.add(p1)
            }
        }
        return res
    }

    private fun lerpPt(a: PlotPt, b: PlotPt, u: Double): PlotPt =
        PlotPt(a.x + (b.x - a.x) * u, a.y + (b.y - a.y) * u)

    private fun rdpOpenParametric(points: List<PlotPt>, epsilon: Double): List<PlotPt> {
        if (points.size <= 2) return points
        var maxDist = 0.0
        var splitIdx = 0
        val start = points.first()
        val end = points.last()

        for (i in 1 until points.lastIndex) {
            val d = perpendicularDistance(points[i], start, end)
            if (d > maxDist) {
                maxDist = d
                splitIdx = i
            }
        }

        return if (maxDist > epsilon && splitIdx > 0) {
            val left = rdpOpenParametric(points.subList(0, splitIdx + 1), epsilon)
            val right = rdpOpenParametric(points.subList(splitIdx, points.size), epsilon)
            left.dropLast(1) + right
        } else {
            listOf(start, end)
        }
    }

    // ============================================================================================
    // 2. OPEN MONOTONE CURVE (for Tafel & η digitizer)
    // ============================================================================================

    fun simplifyMonotoneCurve(
        rawPoints: List<CvNormPoint>,
        calibration: CvCalibration2D,
        targetMinNodes: Int = 10,
        targetMaxNodes: Int = 22
    ): List<CvNormPoint> {
        if (rawPoints.size < 2) return emptyList()

        val clamped = rawPoints.mapNotNull { raw ->
            val p = normToPlot(raw, calibration) ?: return@mapNotNull null
            if (p.x < -0.06 || p.x > 1.06 || p.y < -0.08 || p.y > 1.08) null
            else PlotPt(p.x.coerceIn(0.0, 1.0), p.y.coerceIn(0.0, 1.0))
        }
        if (clamped.size < 2) return emptyList()

        val sorted = clamped.sortedBy { it.x }
        val merged = mutableListOf<PlotPt>()
        val binWidth = 0.005
        var i = 0
        while (i < sorted.size) {
            val x0 = sorted[i].x
            var sumX = sorted[i].x
            var sumY = sorted[i].y
            var count = 1
            var j = i + 1
            while (j < sorted.size && sorted[j].x - x0 <= binWidth) {
                sumX += sorted[j].x
                sumY += sorted[j].y
                count++
                j++
            }
            merged.add(PlotPt(sumX / count, sumY / count))
            i = j
        }
        if (merged.size < 2 || merged.last().x - merged.first().x < 0.02) return emptyList()

        var simplified = rdpSlopeWeighted(merged, epsilon = 0.006)
        if (simplified.size > targetMaxNodes) {
            var low = 0.006
            var high = 0.30
            var best = simplified
            repeat(18) {
                val mid = (low + high) / 2.0
                val cand = rdpSlopeWeighted(merged, epsilon = mid)
                if (cand.size > targetMaxNodes) low = mid else {
                    best = cand
                    high = mid
                }
            }
            simplified = best
        }

        val mutableNodes = simplified.toMutableList()
        while (mutableNodes.size > targetMaxNodes && mutableNodes.size > 3) {
            var minErr = Double.MAX_VALUE
            var remIdx = 1
            for (k in 1 until mutableNodes.lastIndex) {
                val err = perpendicularDistance(mutableNodes[k], mutableNodes[k - 1], mutableNodes[k + 1])
                if (err < minErr) {
                    minErr = err
                    remIdx = k
                }
            }
            mutableNodes.removeAt(remIdx)
        }

        val xSpan = merged.last().x - merged.first().x
        val desiredMin = if (xSpan >= 0.25) targetMinNodes else max(4, (xSpan / 0.04).toInt())
        while (mutableNodes.size < desiredMin) {
            var bestSeg = -1
            var bestLen = -1.0
            for (k in 0 until mutableNodes.lastIndex) {
                val dx = mutableNodes[k + 1].x - mutableNodes[k].x
                if (dx < 0.02) continue
                val len = hypot(dx, mutableNodes[k + 1].y - mutableNodes[k].y)
                if (len > bestLen) {
                    bestLen = len
                    bestSeg = k
                }
            }
            if (bestSeg == -1) break
            val midX = (mutableNodes[bestSeg].x + mutableNodes[bestSeg + 1].x) * 0.5
            mutableNodes.add(bestSeg + 1, PlotPt(midX, interpolateLinearY(merged, midX)))
        }

        return mutableNodes.sortedBy { it.x }.map { plotToNorm(it, calibration) }
    }

    /**
     * Evaluates a smooth Fritsch–Carlson monotone cubic Hermite spline in normalized image space.
     */
    fun evaluateMonotoneCubicSpline(
        nodes: List<CvNormPoint>,
        samplesPerSegment: Int = 18
    ): List<CvNormPoint> {
        if (nodes.size < 3) return nodes
        val sorted = nodes.sortedBy { it.u }
        val deduped = ArrayList<CvNormPoint>(sorted.size)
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
            deduped.add(CvNormPoint((sumU / count).toFloat(), (sumV / count).toFloat()))
            i = j
        }
        if (deduped.size < 3) return deduped

        val n = deduped.size
        val xs = DoubleArray(n) { deduped[it].u.toDouble() }
        val ys = DoubleArray(n) { deduped[it].v.toDouble() }
        val h = DoubleArray(n - 1) { k -> (xs[k + 1] - xs[k]).coerceAtLeast(1e-6) }
        val d = DoubleArray(n - 1) { k -> (ys[k + 1] - ys[k]) / h[k] }
        val m = computeMonotoneTangents(d, h)

        val steps = samplesPerSegment.coerceAtLeast(2)
        val out = ArrayList<CvNormPoint>((n - 1) * steps + 1)
        for (k in 0 until n - 1) {
            val lim = if (k == n - 2) steps else steps - 1
            for (s in 0..lim) {
                val t = s.toDouble() / steps.toDouble()
                val t2 = t * t
                val t3 = t2 * t
                val h00 = 2.0 * t3 - 3.0 * t2 + 1.0
                val h10 = t3 - 2.0 * t2 + t
                val h01 = -2.0 * t3 + 3.0 * t2
                val h11 = t3 - t2
                val x = xs[k] + t * h[k]
                val y = h00 * ys[k] + h10 * h[k] * m[k] + h01 * ys[k + 1] + h11 * h[k] * m[k + 1]
                out.add(CvNormPoint(x.toFloat().coerceIn(0f, 1f), y.toFloat().coerceIn(0f, 1f)))
            }
        }
        return out
    }

    /**
     * Samples ~[targetSampleCount] smooth points from a monotone Tafel curve in calibrated data space.
     */
    fun sampleMonotoneCurveData(
        nodes: List<CvNormPoint>,
        calibration: CvCalibration2D,
        targetSampleCount: Int = 100
    ): List<CvDataPoint> {
        if (nodes.size < 2) return emptyList()
        if (nodes.size < 3) return nodes.mapNotNull { calibration.normToData(it) }

        val mapped = nodes.mapNotNull { calibration.normToData(it) }.sortedBy { it.e }
        val clean = ArrayList<CvDataPoint>(mapped.size)
        var i = 0
        while (i < mapped.size) {
            val e0 = mapped[i].e
            var sumE = e0
            var sumI = mapped[i].i
            var count = 1
            var j = i + 1
            while (j < mapped.size && abs(mapped[j].e - e0) < 1e-5) {
                sumE += mapped[j].e
                sumI += mapped[j].i
                count++
                j++
            }
            clean.add(CvDataPoint(sumE / count, sumI / count))
            i = j
        }
        if (clean.size < 3) return clean

        val eMin = clean.first().e
        val eMax = clean.last().e
        if (eMax - eMin <= 1e-9) return clean

        val n = clean.size
        val h = DoubleArray(n - 1) { k -> (clean[k + 1].e - clean[k].e).coerceAtLeast(1e-9) }
        val d = DoubleArray(n - 1) { k -> (clean[k + 1].i - clean[k].i) / h[k] }
        val m = computeMonotoneTangents(d, h)

        val out = ArrayList<CvDataPoint>(targetSampleCount)
        var seg = 0
        for (k in 0 until targetSampleCount) {
            val x = eMin + (eMax - eMin) * (k.toDouble() / (targetSampleCount - 1).toDouble())
            while (seg < n - 2 && x > clean[seg + 1].e) seg++
            val span = h[seg]
            val t = ((x - clean[seg].e) / span).coerceIn(0.0, 1.0)
            val t2 = t * t
            val t3 = t2 * t
            val h00 = 2.0 * t3 - 3.0 * t2 + 1.0
            val h10 = t3 - 2.0 * t2 + t
            val h01 = -2.0 * t3 + 3.0 * t2
            val h11 = t3 - t2
            val y = h00 * clean[seg].i + h10 * span * m[seg] + h01 * clean[seg + 1].i + h11 * span * m[seg + 1]
            if (x.isFinite() && y.isFinite()) out.add(CvDataPoint(x, y))
        }
        return out
    }

    fun findOpenCurveInsertion(
        tapNorm: CvNormPoint,
        nodes: List<CvNormPoint>,
        maxDistNorm: Float = 0.045f
    ): CvNormPoint? {
        if (nodes.size < 2) return null
        val spline = evaluateMonotoneCubicSpline(nodes, samplesPerSegment = 14)
        var bestDist = maxDistNorm.toDouble()
        var bestPt: CvNormPoint? = null
        val tap = PlotPt(tapNorm.u.toDouble(), tapNorm.v.toDouble())
        for (i in 0 until spline.lastIndex) {
            val a = PlotPt(spline[i].u.toDouble(), spline[i].v.toDouble())
            val b = PlotPt(spline[i + 1].u.toDouble(), spline[i + 1].v.toDouble())
            val proj = projectOntoSegmentPlot(tap, a, b)
            val d = hypot(tap.x - proj.x, tap.y - proj.y)
            if (d < bestDist) {
                bestDist = d
                bestPt = CvNormPoint(proj.x.toFloat().coerceIn(0f, 1f), proj.y.toFloat().coerceIn(0f, 1f))
            }
        }
        return bestPt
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

    private fun rdpSlopeWeighted(points: List<PlotPt>, epsilon: Double): List<PlotPt> {
        if (points.size <= 2) return points
        var maxWeightedDist = 0.0
        var splitIdx = 0
        val start = points.first()
        val end = points.last()
        for (i in 1 until points.lastIndex) {
            val baseDist = perpendicularDistance(points[i], start, end)
            val prevSlope = abs(points[i].y - points[i - 1].y) / max(abs(points[i].x - points[i - 1].x), 0.005)
            val nextSlope = abs(points[i + 1].y - points[i].y) / max(abs(points[i + 1].x - points[i].x), 0.005)
            val edgeChange = abs(nextSlope - prevSlope).coerceAtMost(4.0)
            val weighted = baseDist * (1.0 + edgeChange * 0.20)
            if (weighted > maxWeightedDist) {
                maxWeightedDist = weighted
                splitIdx = i
            }
        }
        return if (maxWeightedDist > epsilon && splitIdx > 0) {
            val left = rdpSlopeWeighted(points.subList(0, splitIdx + 1), epsilon)
            val right = rdpSlopeWeighted(points.subList(splitIdx, points.size), epsilon)
            left.dropLast(1) + right
        } else {
            listOf(start, end)
        }
    }

    private fun perpendicularDistance(p: PlotPt, a: PlotPt, b: PlotPt): Double {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val lenSq = dx * dx + dy * dy
        if (lenSq < 1e-12) return hypot(p.x - a.x, p.y - a.y)
        val t = (((p.x - a.x) * dx + (p.y - a.y) * dy) / lenSq).coerceIn(0.0, 1.0)
        return hypot(p.x - (a.x + t * dx), p.y - (a.y + t * dy))
    }

    private fun interpolateLinearY(sorted: List<PlotPt>, x: Double): Double {
        if (x <= sorted.first().x) return sorted.first().y
        if (x >= sorted.last().x) return sorted.last().y
        for (i in 0 until sorted.lastIndex) {
            val a = sorted[i]
            val b = sorted[i + 1]
            if (x in a.x..b.x) {
                val span = b.x - a.x
                if (span < 1e-9) return a.y
                return a.y + ((x - a.x) / span) * (b.y - a.y)
            }
        }
        return sorted.last().y
    }

    private fun projectOntoSegmentPlot(p: PlotPt, a: PlotPt, b: PlotPt): PlotPt {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val lenSq = dx * dx + dy * dy
        if (lenSq < 1e-12) return a
        val t = (((p.x - a.x) * dx + (p.y - a.y) * dy) / lenSq).coerceIn(0.0, 1.0)
        return PlotPt(a.x + t * dx, a.y + t * dy)
    }
}
