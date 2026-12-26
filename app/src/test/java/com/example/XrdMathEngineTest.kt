package com.example

import com.example.ui.calculators.xrd.XrdAnode
import com.example.ui.calculators.xrd.XrdCalibration2D
import com.example.ui.calculators.xrd.XrdMathEngine
import com.example.ui.calculators.xrd.XrdNormPoint
import com.example.ui.calculators.xrd.XrdPeak
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class XrdMathEngineTest {

    @Test
    fun braggDSpacing_anatase101AndInverseRoundTrip() {
        val d101 = XrdMathEngine.dSpacingAngstrom(25.28, XrdAnode.CU_KA.wavelengthA)
        assertNotNull(d101)
        assertEquals(3.520, d101!!, 0.01)

        val roundTrip = XrdMathEngine.twoThetaFromDSpacing(d101, XrdAnode.CU_KA.wavelengthA)
        assertNotNull(roundTrip)
        assertEquals(25.28, roundTrip!!, 0.01)

        assertNull(XrdMathEngine.dSpacingAngstrom(0.0, 1.5406))
        assertNull(XrdMathEngine.dSpacingAngstrom(180.0, 1.5406))
    }

    @Test
    fun affineCalibration_roundTripsDataAndNormWithTilt() {
        val cal = XrdCalibration2D(
            origin = XrdNormPoint(0.10f, 0.85f),
            xMax = XrdNormPoint(0.92f, 0.81f), // slight tilt
            yMax = XrdNormPoint(0.12f, 0.12f),
            twoThetaMin = 10.0,
            twoThetaMax = 80.0,
            intensityMin = 0.0,
            intensityMax = 100.0
        )
        val norm = cal.dataToNorm(48.05, 65.0)
        assertNotNull(norm)
        val back = cal.normToData(norm!!.u, norm.v)
        assertNotNull(back)
        assertEquals(48.05, back!!.first, 0.05)
        assertEquals(65.0, back.second, 0.05)
    }

    @Test
    fun xyParser_handlesDelimitersCommentsAndHeaders() {
        val text = """
            # Sample XRD export
            2theta, intensity
            10.0, 4.2
            25.28; 100.0
            37.80 20.5
            48.05	35.1
            53.89, 19.8
        """.trimIndent()
        val parsed = XrdMathEngine.parseXyData(text)
        assertEquals(5, parsed.size)
        assertEquals(25.28, parsed[1].twoTheta, 1e-6)
        assertEquals(100.0, parsed[1].intensity, 1e-6)
    }

    @Test
    fun autoPeakFinder_recoversAllSevenAnatasePeaksWithFwhm() {
        val raw = XrdMathEngine.generateAnataseSampleData()
        val peaks = XrdMathEngine.autoFindPeaks(raw, prominencePct = 6.0)
        assertEquals("Expected 7 Anatase peaks, found ${peaks.size}: ${peaks.map { it.twoThetaDeg }}", 7, peaks.size)

        val main = peaks.maxByOrNull { it.relIntensity }!!
        assertEquals(25.28, main.twoThetaDeg, 0.08)
        assertEquals(100.0, main.relIntensity, 0.5)
        assertNotNull(main.fwhmDeg)
        assertEquals(0.56, main.fwhmDeg!!, 0.12)
    }

    @Test
    fun normalizePeaks_scalesStrongestPeakTo100() {
        val peaks = listOf(
            XrdPeak(twoThetaDeg = 25.28, rawIntensity = 2500.0),
            XrdPeak(twoThetaDeg = 48.05, rawIntensity = 875.0)
        )
        val norm = XrdMathEngine.normalizePeaks(peaks)
        assertEquals(100.0, norm[0].relIntensity, 1e-4)
        assertEquals(35.0, norm[1].relIntensity, 1e-4)
    }
}
