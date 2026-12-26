package com.example.timelapse

import com.example.timelapse.ui.TimelapseConfig
import org.junit.Assert.assertEquals
import org.junit.Test

class TimelapseConfigTest {

    @Test
    fun testDefaultCalculations() {
        val config = TimelapseConfig(intervalSeconds = 10, durationMinutes = 60)
        // 60 minutes * 60 = 3600s / 10s = 360 photos
        assertEquals(360, config.totalPhotos)
        assertEquals(12.0f, config.videoDurationSecAt30Fps, 0.01f)
        assertEquals("1h", config.formattedDuration)
        assertEquals("10s", config.formattedInterval)
    }

    @Test
    fun test24HourMaximumCalculations() {
        // 24 hours = 1440 minutes
        val config = TimelapseConfig(intervalSeconds = 30, durationMinutes = 1440)
        // 1440 * 60 = 86400s / 30s = 2880 photos
        assertEquals(2880, config.totalPhotos)
        assertEquals(96.0f, config.videoDurationSecAt30Fps, 0.01f)
        assertEquals("24h", config.formattedDuration)
        assertEquals("30s", config.formattedInterval)
    }

    @Test
    fun testCustomIntervalAndDurationFormatting() {
        val config = TimelapseConfig(intervalSeconds = 90, durationMinutes = 150)
        // 150 min = 2h 30m
        assertEquals("2h 30m", config.formattedDuration)
        // 90 sec = 1m 30s
        assertEquals("1m 30s", config.formattedInterval)
        // 150 * 60 = 9000s / 90s = 100 photos
        assertEquals(100, config.totalPhotos)
        assertEquals(100 / 30f, config.videoDurationSecAt30Fps, 0.01f)
    }

    @Test
    fun testFocusModeOptions() {
        val defaultConfig = TimelapseConfig()
        assertEquals(com.example.timelapse.model.TimelapseFocusMode.AUTO, defaultConfig.focusMode)

        val macroConfig = defaultConfig.copy(focusMode = com.example.timelapse.model.TimelapseFocusMode.MACRO)
        assertEquals(com.example.timelapse.model.TimelapseFocusMode.MACRO, macroConfig.focusMode)
        assertEquals("Macro (Close-up)", macroConfig.focusMode.displayName)

        val infinityConfig = defaultConfig.copy(focusMode = com.example.timelapse.model.TimelapseFocusMode.INFINITY)
        assertEquals(com.example.timelapse.model.TimelapseFocusMode.INFINITY, infinityConfig.focusMode)
        assertEquals("Infinity (Far)", infinityConfig.focusMode.displayName)
    }

    @Test
    fun testOutputFpsVideoDurationCalculation() {
        // 360 photos (10s interval over 60m)
        val config24 = TimelapseConfig(intervalSeconds = 10, durationMinutes = 60, outputFps = 24)
        assertEquals(360, config24.totalPhotos)
        assertEquals(15.0f, config24.estimatedVideoSeconds, 0.01f)

        val config30 = TimelapseConfig(intervalSeconds = 10, durationMinutes = 60, outputFps = 30)
        assertEquals(12.0f, config30.estimatedVideoSeconds, 0.01f)

        val config60 = TimelapseConfig(intervalSeconds = 10, durationMinutes = 60, outputFps = 60)
        assertEquals(6.0f, config60.estimatedVideoSeconds, 0.01f)
    }

    @Test
    fun testLowFpsVideoDurationCalculations() {
        // 30 photos (10s interval over 5m = 300s / 10s = 30 photos)
        val expectedByFps = mapOf(
            1 to 30.0f,
            2 to 15.0f,
            5 to 6.0f,
            10 to 3.0f,
            15 to 2.0f
        )

        for ((fps, expectedSeconds) in expectedByFps) {
            val config = TimelapseConfig(intervalSeconds = 10, durationMinutes = 5, outputFps = fps)
            assertEquals(30, config.totalPhotos)
            assertEquals("Mismatch for ${fps}fps", expectedSeconds, config.estimatedVideoSeconds, 0.01f)
        }
    }

    @Test
    fun testVideoStitcherPresentationTimestampsAcrossAllFpsPresets() {
        val supportedFps = listOf(1, 2, 5, 10, 15, 24, 30, 60)
        for (fps in supportedFps) {
            assertEquals(0L, com.example.timelapse.video.VideoStitcher.calculatePresentationTimeUs(0L, fps))
            val expectedSecondMarkUs = 1_000_000L
            assertEquals(
                "At ${fps}fps, frame index $fps should occur at 1.0s",
                expectedSecondMarkUs,
                com.example.timelapse.video.VideoStitcher.calculatePresentationTimeUs(fps.toLong(), fps)
            )
            // Verify strictly monotonic timestamps for sequential frames
            var prev = -1L
            for (frame in 0L..10L) {
                val pts = com.example.timelapse.video.VideoStitcher.calculatePresentationTimeUs(frame, fps)
                org.junit.Assert.assertTrue("PTS must increase monotonically at ${fps}fps", pts > prev)
                prev = pts
            }
        }

        // Verify exact microsecond spacing for low FPS values
        assertEquals(1_000_000L, com.example.timelapse.video.VideoStitcher.calculatePresentationTimeUs(1L, 1))
        assertEquals(500_000L, com.example.timelapse.video.VideoStitcher.calculatePresentationTimeUs(1L, 2))
        assertEquals(200_000L, com.example.timelapse.video.VideoStitcher.calculatePresentationTimeUs(1L, 5))
        assertEquals(100_000L, com.example.timelapse.video.VideoStitcher.calculatePresentationTimeUs(1L, 10))
        assertEquals(66_666L, com.example.timelapse.video.VideoStitcher.calculatePresentationTimeUs(1L, 15))

        // Clamp invalid/zero frame rates safely
        assertEquals(1_000_000L, com.example.timelapse.video.VideoStitcher.calculatePresentationTimeUs(1L, 0))
        assertEquals(1_000_000L, com.example.timelapse.video.VideoStitcher.calculatePresentationTimeUs(1L, -5))
    }
}
