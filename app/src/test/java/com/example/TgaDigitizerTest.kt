package com.example

import com.example.ui.calculators.physical.kissinger.TgaCalibration2D
import com.example.ui.calculators.physical.kissinger.TgaMathEngine
import com.example.ui.calculators.physical.kissinger.TgaNormPoint
import com.example.ui.calculators.physical.kissinger.TgaSampleGenerator
import com.example.ui.calculators.physical.kissinger.TgaTempUnit
import com.example.ui.calculators.physical.kissinger.TgaYMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TgaDigitizerTest {

    @Test
    fun affineCalibration_handlesTiltedAxesCleanly() {
        val tilted = TgaCalibration2D(
            origin = TgaNormPoint(0.15, 0.85),
            xMax = TgaNormPoint(0.90, 0.78), // tilted upward slightly
            yMax = TgaNormPoint(0.11, 0.14), // tilted left slightly
            tMin = 100.0,
            tMax = 600.0,
            yMin = 0.0,
            yMaxVal = 100.0
        )
        val norm = tilted.dataToNorm(350.0, 50.0)
        assertNotNull(norm)
        val back = tilted.normToData(norm!!.x, norm.y)
        assertNotNull(back)
        assertEquals(350.0, back!!.first, 1e-6)
        assertEquals(50.0, back.second, 1e-6)
    }

    @Test
    fun sampleTgaCurves_extractMonotonicAlphaDtgPeaksAndIsoMatrix() {
        val cal = TgaSampleGenerator.sampleCalibration(TgaTempUnit.CELSIUS)
        val curves = TgaSampleGenerator.generateSampleCurves(TgaTempUnit.CELSIUS)
        assertEquals(4, curves.size)

        val extracted = curves.mapNotNull { TgaMathEngine.extractCurve(it, cal, TgaYMode.WEIGHT_PCT) }
        assertEquals(4, extracted.size)
        assertTrue(extracted.all { it.isReady })
        assertTrue(extracted.all { it.residualCharPct in 11.0..14.0 })

        // Verify DTG peak Tp increases strictly with heating rate β
        val peaks = extracted.sortedBy { it.betaValue }.mapNotNull { it.dtgPeakTemp }
        assertEquals(4, peaks.size)
        for (i in 0 until peaks.lastIndex) {
            assertTrue("Expected Tp to shift upward with β: $peaks", peaks[i + 1] > peaks[i])
        }

        // Verify all 9 ICTAC α levels extracted and T(0.5) increases with β
        val matrix = TgaMathEngine.buildIsoMatrix(extracted, TgaTempUnit.CELSIUS)
        assertEquals(4, matrix.rows.size)
        assertEquals(9, matrix.alphas.size)
        val t50s = matrix.rows.mapNotNull { it.tempsAtAlphaK[0.50] }
        assertEquals(4, t50s.size)
        for (i in 0 until t50s.lastIndex) {
            assertTrue("Expected T(0.5) to shift upward with β: $t50s", t50s[i + 1] > t50s[i])
        }
    }

    @Test
    fun csvParser_skipsHeadersAndParsesTempWeightPairs() {
        val parsed = TgaMathEngine.parseTgaCsv(
            "Temperature_C,Weight_pct\n100, 100.0\n300; 88.5\n400\t22.1\n550, 12.4\n"
        )
        assertEquals(4, parsed.size)
        assertEquals(100.0, parsed.first().first, 1e-6)
        assertEquals(12.4, parsed.last().second, 1e-6)
    }
}
