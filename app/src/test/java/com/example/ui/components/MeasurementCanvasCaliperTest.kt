package com.example.ui.components

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.hypot

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MeasurementCanvasCaliperTest {

    @Test
    fun `caliper measurement line sits near jaw tips with 6-10dp overhang and 56dp handle stem`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val view = MeasurementCanvasView(app)
        val density = app.resources.displayMetrics.density.coerceAtLeast(1f)

        val x1 = 120f
        val y1 = 200f
        val x2 = 280f
        val y2 = 200f

        val geo = view.computeCaliperGeometry(x1, y1, x2, y2, forcedSideSign = 1f)
        val tipOverhangDp = hypot((geo.jaw1TopX - x1).toDouble(), (geo.jaw1TopY - y1).toDouble()) / density
        val handleStemDp = hypot((geo.handle1X - x1).toDouble(), (geo.handle1Y - y1).toDouble()) / density
        val lowerStemDp = hypot((geo.jaw1BottomX - x1).toDouble(), (geo.jaw1BottomY - y1).toDouble()) / density

        assertTrue("Tip overhang should be 6dp..10dp, was $tipOverhangDp", tipOverhangDp in 6.0..10.0)
        assertEquals(56.0, handleStemDp, 0.1)
        assertEquals(70.0, lowerStemDp, 0.1)
        val tipToStemRatio = tipOverhangDp / handleStemDp
        assertTrue(
            "Tip overhang should be roughly 12%-15% of handle stem length, was ${tipToStemRatio * 100}%",
            tipToStemRatio in 0.11..0.18
        )
        assertEquals(160f, geo.pixelDistance, 0.01f)
    }

    @Test
    fun `caliper renders tapered tips and stems across diagonal orientations without error`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val view = MeasurementCanvasView(app)
        view.layout(0, 0, 500, 500)

        val bmp = Bitmap.createBitmap(500, 500, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        view.draw(canvas)

        val geoDiag = view.computeCaliperGeometry(100f, 120f, 240f, 260f)
        val d = app.resources.displayMetrics.density.coerceAtLeast(1f)
        assertEquals(view.caliperJawUpperExtPx, hypot(geoDiag.jaw2TopX - 240f, geoDiag.jaw2TopY - 260f), 0.1f)
        assertEquals(56f * d, hypot(geoDiag.handle2X - 240f, geoDiag.handle2Y - 260f), 0.1f)
    }
}
