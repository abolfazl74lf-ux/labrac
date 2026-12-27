package com.example

import com.example.ui.calculators.tga.TgaDtgCalibration2D
import com.example.ui.calculators.tga.TgaDtgEngine
import com.example.ui.calculators.tga.TgaDtgNormPoint
import com.example.ui.calculators.tga.TgaDtgSamplePreset
import com.example.ui.calculators.tga.TgaDtgYUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TgaDtgEngineTest {

    @Test
    fun samplePresets_generateRealisticResiduesAndTemperatureRanges() {
        val hydrogel = TgaDtgEngine.generateSamplePoints(TgaDtgSamplePreset.HYDROGEL_NANOCOMPOSITE)
        assertTrue(hydrogel.size >= 80)
        assertEquals(14.0, hydrogel.last().weightPct, 1.0)
        assertTrue(hydrogel.first().weightPct > 98.0)

        val oxalate = TgaDtgEngine.generateSamplePoints(TgaDtgSamplePreset.CALCIUM_OXALATE)
        assertEquals(38.4, oxalate.last().weightPct, 0.8)

        val frBlend = TgaDtgEngine.generateSamplePoints(TgaDtgSamplePreset.FLAME_RETARDANT_POLYMER)
        assertEquals(28.0, frBlend.last().weightPct, 0.8)
    }

    @Test
    fun parseRawCsv_skipsHeadersAndHandlesMultipleDelimiters() {
        val csv = """
            # TGA Instrument Export
            Temperature_C, Weight_Pct
            25, 100.0
            150; 92.5
            350	61.2
            600 18.4
        """.trimIndent()
        val parsed = TgaDtgEngine.parseRawCsv(csv, TgaDtgYUnit.WEIGHT_PCT, 10.0)
        assertEquals(4, parsed.size)
        assertEquals(25.0, parsed[0].temperatureC, 1e-6)
        assertEquals(100.0, parsed[0].weightPct, 1e-6)
        assertEquals(92.5, parsed[1].weightPct, 1e-6)
        assertEquals(61.2, parsed[2].weightPct, 1e-6)
        assertEquals(18.4, parsed[3].weightPct, 1e-6)
    }

    @Test
    fun parseRawCsv_convertsMassMgToCanonicalWeightPct() {
        val txt = """
            Temp, Mass_mg
            30, 8.0
            500, 2.0
        """.trimIndent()
        val parsed = TgaDtgEngine.parseRawCsv(txt, TgaDtgYUnit.MASS_MG, initialMassMg = 8.0)
        assertEquals(2, parsed.size)
        assertEquals(100.0, parsed[0].weightPct, 1e-6)
        assertEquals(25.0, parsed[1].weightPct, 1e-6)
    }

    @Test
    fun calibration2D_handlesTiltedAffineRoundTrip() {
        val cal = TgaDtgCalibration2D(
            origin = TgaDtgNormPoint(0.10f, 0.86f),
            xMax = TgaDtgNormPoint(0.92f, 0.82f), // slightly tilted X axis
            yMax = TgaDtgNormPoint(0.12f, 0.10f), // slightly tilted Y axis
            tMinC = 25.0,
            tMaxC = 800.0,
            yMin = 0.0,
            yMaxVal = 100.0
        )
        val norm = cal.dataToNorm(412.5, 58.0)
        assertNotNull(norm)
        val roundTrip = cal.normToData(norm!!.u, norm.v)
        assertNotNull(roundTrip)
        assertEquals(412.5, roundTrip!!.first, 0.1)
        assertEquals(58.0, roundTrip.second, 0.1)
    }

    @Test
    fun sortAndNormalizeTo100_ordersAndNormalizesStart() {
        val raw = TgaDtgEngine.parseRawCsv("400, 40\n25, 80\n200, 60", TgaDtgYUnit.WEIGHT_PCT, 10.0)
        val cal = TgaDtgEngine.defaultCalibration()
        val normalized = TgaDtgEngine.sortAndNormalizeTo100(raw, cal)
        assertEquals(25.0, normalized.first().temperatureC, 1e-6)
        assertEquals(100.0, normalized.first().weightPct, 1e-6)
        assertEquals(75.0, normalized[1].weightPct, 1e-6)
        assertEquals(50.0, normalized[2].weightPct, 1e-6)
    }
}
