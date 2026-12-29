package com.example.ui.components.imageprep

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class LabImagePrepTest {

    @Test
    fun testColorAccurateMode_forcesEnhanceOffAndLosslessPng() {
        val params = ImagePrepParams(
            mode = ImagePrepMode.COLOR_ACCURATE,
            enhanceScan = true
        )
        assertFalse(ImagePrepMode.COLOR_ACCURATE.allowsScanEnhance)
        assertTrue(ImagePrepMode.COLOR_ACCURATE.usesLosslessPng)
        assertFalse(params.effectiveEnhanceScan)

        val chartParams = ImagePrepParams(
            mode = ImagePrepMode.CHART_OR_SPECTRUM,
            enhanceScan = true
        )
        assertTrue(chartParams.effectiveEnhanceScan)
        assertFalse(ImagePrepMode.CHART_OR_SPECTRUM.usesLosslessPng)
    }

    @Test
    fun testNormQuad_convexityGuardAndBilinearInterpolation() {
        assertTrue(NormQuad.DEFAULT.isStrictlyConvex())

        // Bowtie / self-intersecting quad must fail convexity check
        val bowtie = NormQuad(
            tl = Offset(0.1f, 0.1f),
            tr = Offset(0.9f, 0.9f),
            br = Offset(0.9f, 0.1f),
            bl = Offset(0.1f, 0.9f)
        )
        assertFalse(bowtie.isStrictlyConvex())

        // Out-of-bounds corner must fail
        val outOfBounds = NormQuad.DEFAULT.copy(tl = Offset(-0.1f, 0.1f))
        assertFalse(outOfBounds.isStrictlyConvex())

        // Center of default quad is (0.5, 0.5)
        val center = NormQuad.DEFAULT.bilerp(0.5f, 0.5f)
        assertEquals(0.5f, center.x, 1e-5f)
        assertEquals(0.5f, center.y, 1e-5f)
    }

    @Test
    fun testComputePerspectiveOutputSize_preservesAspectAndClamps() {
        val full = NormQuad.FULL
        val (w, h) = LabImageProcessor.computePerspectiveOutputSize(2000, 1000, full)
        assertEquals(2000, w)
        assertEquals(1000, h)

        val (clampedW, clampedH) = LabImageProcessor.computePerspectiveOutputSize(5000, 100, full)
        assertEquals(2400, clampedW)
        assertEquals(300, clampedH)
    }

    @Test
    fun testProcessAndSave_writesPngForColorAccurateAndJpgForSpectrum() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val src = Bitmap.createBitmap(800, 600, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(42, 138, 196))
        }

        val pngUri = LabImageProcessor.processAndSave(
            context = app,
            source = src,
            params = ImagePrepParams(
                mode = ImagePrepMode.COLOR_ACCURATE,
                cropMode = ImageCropMode.PERSPECTIVE,
                quad = NormQuad.DEFAULT,
                enhanceScan = true // Must be ignored in COLOR_ACCURATE
            )
        )
        assertNotNull(pngUri)
        val pngFile = File(pngUri!!.path!!)
        assertTrue(pngFile.exists())
        assertTrue(pngFile.name.endsWith(".png"))
        assertEquals(LabImageProcessor.CACHE_SUBDIR, pngFile.parentFile?.name)

        val jpgUri = LabImageProcessor.processAndSave(
            context = app,
            source = src,
            params = ImagePrepParams(
                mode = ImagePrepMode.CHART_OR_SPECTRUM,
                cropMode = ImageCropMode.RECT_CROP,
                quad = NormQuad.DEFAULT,
                fineTiltDeg = 3.5f,
                enhanceScan = false
            )
        )
        assertNotNull(jpgUri)
        val jpgFile = File(jpgUri!!.path!!)
        assertTrue(jpgFile.exists())
        assertTrue(jpgFile.name.endsWith(".jpg"))

        src.recycle()
        Unit
    }

    @Test
    fun testPruneOldCacheFiles_keepsNewestMaxFiles() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val tempDir = File(app.cacheDir, "labrac_prep_prune_test").apply {
            deleteRecursively()
            mkdirs()
        }
        val baseTime = 1_700_000_000_000L
        for (i in 1..35) {
            val f = File(tempDir, "f_$i.png")
            f.writeBytes(byteArrayOf(1, 2, 3))
            f.setLastModified(baseTime + i * 1000L)
        }
        LabImageProcessor.pruneOldCacheFiles(tempDir, maxFiles = 30)
        val remaining = tempDir.listFiles()?.toList().orEmpty()
        assertEquals(30, remaining.size)
        assertFalse(File(tempDir, "f_1.png").exists())
        assertTrue(File(tempDir, "f_35.png").exists())
        tempDir.deleteRecursively()
    }

    @Test
    fun testAskBeforeImportPreference_defaultsTrueAndPersists() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        assertTrue(LabImageProcessor.isAskBeforeImportEnabled(app))
        LabImageProcessor.setAskBeforeImportEnabled(app, false)
        assertFalse(LabImageProcessor.isAskBeforeImportEnabled(app))
        LabImageProcessor.setAskBeforeImportEnabled(app, true)
        assertTrue(LabImageProcessor.isAskBeforeImportEnabled(app))
    }
}
