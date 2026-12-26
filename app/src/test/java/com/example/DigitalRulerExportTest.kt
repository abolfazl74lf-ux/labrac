package com.example

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.ui.geometry.Offset
import com.example.ui.calculators.ruler.Particle
import com.example.ui.calculators.ruler.ParticleLabelMode
import com.example.ui.calculators.ruler.ParticleLabelPlacement
import com.example.ui.calculators.ruler.ParticleRecord
import com.example.ui.calculators.ruler.computeParticleLabelBox
import com.example.ui.calculators.ruler.formatCompactDiameter
import com.example.ui.calculators.ruler.formatParticleLabelLines
import com.example.ui.calculators.ruler.generateAnnotatedBitmap
import com.example.ui.calculators.ruler.generateCsvData
import com.example.ui.calculators.ruler.toParticle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class DigitalRulerExportTest {

    @Test
    fun testGenerateCsvData() {
        val particles = listOf(
            Particle(
                id = 1,
                center = Offset(100f, 150f),
                radius = 20f,
                area = 1256.64f,
                diameterNm = 20.456f,
                areaNm2 = 328.789f
            ),
            Particle(
                id = 2,
                center = Offset(300f, 250f),
                radius = 15f,
                area = 706.86f,
                diameterNm = 15.123f,
                areaNm2 = 179.601f
            )
        )

        val csv = generateCsvData(particles)
        val lines = csv.trim().split("\n")

        assertEquals(3, lines.size)
        assertEquals("Particle ID,Diameter (nm),Area (nm^2)", lines[0].trim())
        assertEquals("1,20.46,328.79", lines[1].trim())
        assertEquals("2,15.12,179.60", lines[2].trim())
    }

    @Test
    fun testToParticleConversion() {
        val record = ParticleRecord(
            id = 7,
            x = 80f,
            y = 120f,
            radiusPx = 30f,
            diameterRealWorld = 30.0f,
            areaPx = 2827.4f
        )
        // 2.0 pixels per nm -> radius in nm = 15 nm (diameter = 30 nm), area in nm^2 = PI * 15^2 ≈ 706.86 nm^2
        val particle = record.toParticle(pixelsPerUnit = 2.0f)

        assertEquals(7, particle.id)
        assertEquals(80f, particle.center.x, 0.01f)
        assertEquals(120f, particle.center.y, 0.01f)
        assertEquals(30.0f, particle.diameterNm, 0.01f)
        assertEquals(706.86f, particle.areaNm2, 1.0f)
    }

    @Test
    fun testFormatParticleLabelLinesAcrossAllModesAndUnits() {
        assertEquals("18.4 nm", formatCompactDiameter(18.44f, "nm"))
        assertEquals("2.45 μm", formatCompactDiameter(2.451f, "μm"))
        assertEquals("0.85 mm", formatCompactDiameter(0.854f, "mm"))
        assertEquals("124 px", formatCompactDiameter(124.3f, "px"))

        assertEquals(
            listOf("#24"),
            formatParticleLabelLines(24, 18.4f, "nm", ParticleLabelMode.ID_ONLY)
        )
        assertEquals(
            listOf("#24M"),
            formatParticleLabelLines(24, 18.4f, "nm", ParticleLabelMode.ID_ONLY, isManual = true, isContourOrLasso = true)
        )
        assertEquals(
            listOf("18.4 nm"),
            formatParticleLabelLines(24, 18.4f, "nm", ParticleLabelMode.SIZE_ONLY)
        )
        assertEquals(
            listOf("#24", "18.4 nm"),
            formatParticleLabelLines(24, 18.4f, "nm", ParticleLabelMode.ID_AND_SIZE)
        )
        assertEquals(
            emptyList<String>(),
            formatParticleLabelLines(24, 18.4f, "nm", ParticleLabelMode.NONE)
        )
    }

    @Test
    fun testGenerateAnnotatedBitmap() {
        val baseBmp = Bitmap.createBitmap(400, 400, Bitmap.Config.ARGB_8888)
        val initialPixels = IntArray(400 * 400) { Color.BLACK }
        baseBmp.setPixels(initialPixels, 0, 400, 0, 0, 400, 400)

        val particles = listOf(
            Particle(
                id = 1,
                center = Offset(100f, 100f),
                radius = 25f,
                area = 1963.5f,
                diameterNm = 25f,
                areaNm2 = 490.87f
            )
        )

        val annotated = generateAnnotatedBitmap(baseBmp, particles)
        assertNotNull("Annotated bitmap must be created", annotated)
        assertEquals(400, annotated.width)
        assertEquals(400, annotated.height)
        assertTrue("Annotated bitmap must be mutable", annotated.isMutable)
    }

    @Test
    fun testGenerateAnnotatedBitmapAllLabelModesAndEdgeClamping() {
        val baseBmp = Bitmap.createBitmap(400, 400, Bitmap.Config.ARGB_8888)
        val initialPixels = IntArray(400 * 400) { Color.DKGRAY }
        baseBmp.setPixels(initialPixels, 0, 400, 0, 0, 400, 400)

        val particles = listOf(
            // Edge particle near top-left & bottom-right plus LINE & CIRCLE particles
            Particle(
                id = 26,
                center = Offset(392f, 390f),
                radius = 12f,
                area = 452.4f,
                diameterNm = 18.4f,
                areaNm2 = 265.9f
            ),
            Particle(
                id = 27,
                center = Offset(10f, 12f),
                radius = 8f,
                area = 201.1f,
                diameterNm = 6.25f,
                areaNm2 = 30.7f,
                manualShapeType = "LINE",
                lineStart = Offset(4f, 12f),
                lineEnd = Offset(16f, 12f)
            ),
            Particle(
                id = 30,
                center = Offset(200f, 200f),
                radius = 40f,
                area = 5026.5f,
                diameterNm = 42.1f,
                areaNm2 = 1392.0f,
                manualShapeType = "CIRCLE"
            )
        )

        for (mode in ParticleLabelMode.entries) {
            val out = generateAnnotatedBitmap(
                baseBitmap = baseBmp,
                particles = particles,
                labelMode = mode,
                unit = "nm"
            )
            assertNotNull(out)
            assertEquals(400, out.width)
            assertEquals(400, out.height)
            assertTrue(out.isMutable)
        }

        // Verify stacked 2-line layout and strict bounds clamping near bottom-right & top-left edges
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val lines = formatParticleLabelLines(26, 18.4f, "nm", ParticleLabelMode.ID_AND_SIZE)
        assertEquals(listOf("#26", "18.4 nm"), lines)

        val bottomRightBox = computeParticleLabelBox(
            lines = lines,
            anchorX = 395f,
            anchorY = 395f,
            placement = ParticleLabelPlacement.CENTER_INSIDE_OR_BESIDE,
            particleRadiusPx = 12f,
            primaryTextSizePx = 16f,
            containerWidth = 400f,
            containerHeight = 400f,
            measurePaint = paint
        )!!
        assertTrue(bottomRightBox.left >= bottomRightBox.edgePad)
        assertTrue(bottomRightBox.top >= bottomRightBox.edgePad)
        assertTrue(bottomRightBox.left + bottomRightBox.maxLineWidth <= 400f - bottomRightBox.edgePad + 0.01f)
        assertTrue(bottomRightBox.top + bottomRightBox.totalHeight <= 400f - bottomRightBox.edgePad + 0.01f)
        assertTrue(bottomRightBox.lineSizes[1] < bottomRightBox.lineSizes[0])

        val topLeftBox = computeParticleLabelBox(
            lines = lines,
            anchorX = 4f,
            anchorY = 4f,
            placement = ParticleLabelPlacement.CENTER_ABOVE,
            particleRadiusPx = 8f,
            primaryTextSizePx = 16f,
            containerWidth = 400f,
            containerHeight = 400f,
            measurePaint = paint
        )!!
        assertTrue(topLeftBox.left >= topLeftBox.edgePad)
        assertTrue(topLeftBox.top >= topLeftBox.edgePad)
        assertTrue(topLeftBox.left + topLeftBox.maxLineWidth <= 400f - topLeftBox.edgePad + 0.01f)
        assertTrue(topLeftBox.top + topLeftBox.totalHeight <= 400f - topLeftBox.edgePad + 0.01f)
    }
}
