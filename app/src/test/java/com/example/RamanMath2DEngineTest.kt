package com.example

import com.example.data.ir.CalibrationAnchor
import com.example.data.ir.IrCalibrationAxis
import com.example.data.raman.RamanCalibration2D
import com.example.data.raman.RamanCalibration2DEngine
import com.example.data.raman.RamanCompoundMatcher
import com.example.data.raman.RamanRefPeak
import com.example.data.raman.RamanReferenceCompound
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RamanMath2DEngineTest {

    @Test
    fun affine2D_roundTripWorksOnTiltedAxes() {
        val axis = IrCalibrationAxis(
            startAnchor = CalibrationAnchor(normalizedX = 0.10f, wavenumber = 200f, normalizedY = 0.85f),
            endAnchor = CalibrationAnchor(normalizedX = 0.90f, wavenumber = 3400f, normalizedY = 0.79f),
            midAnchor = null,
            axisY = 0.82f
        )
        val cal2d = RamanCalibration2D(
            iMin = 100f,
            iMax = 2100f,
            yMaxAnchorX = 0.13f, // Tilted upward-right camera perspective
            yMaxAnchorY = 0.12f,
            autoNormalize = true
        )

        val targetShift = 1600f
        val targetIntensity = 1350f
        val (nx, ny) = RamanCalibration2DEngine.projectToNormalized(targetShift, targetIntensity, axis, cal2d)
        val recoveredShift = RamanCalibration2DEngine.calculateShift2D(nx, ny, axis, cal2d)
        val recoveredInt = RamanCalibration2DEngine.calculateIntensity(nx, ny, axis, cal2d)

        assertEquals(targetShift, recoveredShift, 2.0f)
        assertEquals(targetIntensity, recoveredInt, 5.0f)
    }

    @Test
    fun computeRelativeIntensities_handlesCustomCountsAndAutoNormalize() {
        val raw = linkedMapOf(
            "p1" to 4500f,
            "p2" to 2500f,
            "p3" to 500f
        )
        val normalized = RamanCalibration2DEngine.computeRelativeIntensities(
            rawIntensities = raw,
            iMin = 500f,
            iMax = 5500f,
            autoNormalize = true
        )
        assertEquals(100f, normalized["p1"]!!, 0.01f)
        assertEquals(50f, normalized["p2"]!!, 0.01f)
        assertEquals(0f, normalized["p3"]!!, 0.01f)

        val axisScaled = RamanCalibration2DEngine.computeRelativeIntensities(
            rawIntensities = raw,
            iMin = 500f,
            iMax = 5500f,
            autoNormalize = false
        )
        assertEquals(80f, axisScaled["p1"]!!, 0.01f)
        assertEquals(40f, axisScaled["p2"]!!, 0.01f)
        assertEquals(0f, axisScaled["p3"]!!, 0.01f)
    }

    @Test
    fun matchCompounds2D_separatesMatchingRatioFromInvertedRatio() {
        val matchedRatios = RamanReferenceCompound(
            id = "PS-EXACT",
            name = "Polystyrene Exact",
            category = "Polymer",
            source = "Unit",
            peaks = listOf(
                RamanRefPeak(1002f, 100f),
                RamanRefPeak(1438f, 55f),
                RamanRefPeak(1602f, 78f),
                RamanRefPeak(2920f, 88f),
                RamanRefPeak(3059f, 68f)
            )
        )
        val invertedRatios = RamanReferenceCompound(
            id = "COPOLY-INV",
            name = "Inverted Copolymer",
            category = "Polymer",
            source = "Unit",
            peaks = listOf(
                RamanRefPeak(1002f, 20f),
                RamanRefPeak(1438f, 100f),
                RamanRefPeak(1602f, 25f),
                RamanRefPeak(2920f, 30f),
                RamanRefPeak(3059f, 95f)
            )
        )

        val hits = RamanCompoundMatcher.matchCompounds(
            userPinShifts = listOf(1002f, 1438f, 1602f, 2920f, 3059f),
            userPinIntensities = listOf(100f, 55f, 78f, 88f, 68f),
            library = listOf(invertedRatios, matchedRatios),
            toleranceCm = 20f
        )

        assertEquals(2, hits.size)
        assertEquals("PS-EXACT", hits[0].compound.id)
        assertTrue(
            "Expected exact ratio (${hits[0].scorePct}%) to beat inverted (${hits[1].scorePct}%) by >= 20 pts",
            hits[0].scorePct - hits[1].scorePct >= 20
        )
        val row1002 = hits[0].peakMatches.first { it.refShift == 1002f }
        assertNotNull(row1002.userIntensityPct)
        assertEquals(100f, row1002.userIntensityPct!!, 0.1f)
    }

    @Test
    fun matchCompounds2D_penalizesMissingMajorReferencePeakAndPopulatesPinIntensity() {
        val complete = RamanReferenceCompound(
            id = "COMPLETE",
            name = "Complete Match",
            category = "Polymer",
            source = "Unit",
            peaks = listOf(
                RamanRefPeak(1000f, 100f),
                RamanRefPeak(1600f, 75f)
            )
        )
        val missingMajor = RamanReferenceCompound(
            id = "MISSING-MAJOR",
            name = "Missing Major",
            category = "Polymer",
            source = "Unit",
            peaks = listOf(
                RamanRefPeak(1000f, 100f),
                RamanRefPeak(1600f, 75f),
                RamanRefPeak(2200f, 90f) // Strong peak inside [0, 3500] missing from user pins!
            )
        )

        val hits = RamanCompoundMatcher.matchCompounds(
            userPinShifts = listOf(1000f, 1600f),
            userPinIntensities = listOf(100f, 75f),
            library = listOf(missingMajor, complete),
            toleranceCm = 20f,
            minShift = 0f,
            maxShift = 3500f
        )
        assertEquals("COMPLETE", hits[0].compound.id)
        assertTrue(
            "Expected complete (${hits[0].scorePct}%) > missing major (${hits[1].scorePct}%)",
            hits[0].scorePct > hits[1].scorePct
        )
    }

    @Test
    fun matchCompounds2D_weightsStrongPinMoreThanWeakPin() {
        val refA = RamanReferenceCompound(
            id = "MATCH-STRONG",
            name = "Matches Strong",
            category = "Polymer",
            source = "Unit",
            peaks = listOf(RamanRefPeak(1000f, 100f))
        )
        val refB = RamanReferenceCompound(
            id = "MATCH-WEAK",
            name = "Matches Weak",
            category = "Polymer",
            source = "Unit",
            peaks = listOf(RamanRefPeak(1450f, 100f))
        )
        val hits = RamanCompoundMatcher.matchCompounds(
            userPinShifts = listOf(1000f, 1450f),
            userPinIntensities = listOf(100f, 20f),
            library = listOf(refB, refA),
            toleranceCm = 20f
        )
        assertEquals("MATCH-STRONG", hits[0].compound.id)
        assertTrue(hits[0].scorePct > hits[1].scorePct)
    }
}
