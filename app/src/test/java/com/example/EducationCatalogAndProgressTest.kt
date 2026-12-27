package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.ui.education.EducationCatalog
import com.example.ui.education.EducationCategory
import com.example.ui.education.EducationProgressStore
import com.example.ui.education.isSafeHttpUrl
import com.example.ui.education.toEmbeddableVideoUrl
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class EducationCatalogAndProgressTest {

    @Test
    fun catalog_hasSixUniqueStarterVideosWithValidMetadata() {
        val videos = EducationCatalog.videos
        assertEquals(6, videos.size)
        assertEquals(6, videos.map { it.id }.toSet().size)
        assertTrue(videos.any { it.category == EducationCategory.GETTING_STARTED })
        assertTrue(videos.any { it.category == EducationCategory.LAB_TECHNIQUES })
        assertTrue(videos.any { it.category == EducationCategory.SPECTROSCOPY })
        assertTrue(videos.any { it.category == EducationCategory.KINETICS_STABILITY })
        videos.filter { it.linkedToolId != null }.forEach { video ->
            assertNotNull(
                "Missing label for ${video.linkedToolId}",
                EducationCatalog.resolveLinkedToolLabel(video.linkedToolId)
            )
        }
    }

    @Test
    fun urlHelpers_validateSchemesAndConvertEmbeds() {
        assertTrue(isSafeHttpUrl("https://www.youtube.com/watch?v=abc123"))
        assertTrue(isSafeHttpUrl("http://example.com/video.mp4"))
        assertFalse(isSafeHttpUrl(""))
        assertFalse(isSafeHttpUrl("javascript:alert(1)"))
        assertFalse(isSafeHttpUrl("file:///sdcard/movie.mp4"))

        assertEquals(
            "https://www.youtube.com/embed/dQw4w9WgXcQ?rel=0",
            toEmbeddableVideoUrl("https://www.youtube.com/watch?v=dQw4w9WgXcQ")
        )
        assertEquals(
            "https://www.youtube.com/embed/dQw4w9WgXcQ?rel=0",
            toEmbeddableVideoUrl("https://youtu.be/dQw4w9WgXcQ")
        )
        assertEquals(
            "https://www.aparat.com/video/video/embed/videohash/xyz78/vt/frame",
            toEmbeddableVideoUrl("https://www.aparat.com/v/xyz78")
        )
        assertEquals(
            "https://player.vimeo.com/video/12345678",
            toEmbeddableVideoUrl("https://vimeo.com/12345678")
        )
    }

    @Test
    fun progressStore_persistsWatchedAndBookmarkedAcrossReloads() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = EducationProgressStore(context)

        store.markWatched("getting_started_labrac")
        store.toggleBookmarked("uv_vis_band_gap_tauc")

        val reloaded = EducationProgressStore(context)
        assertTrue("getting_started_labrac" in reloaded.state.value.watchedVideoIds)
        assertTrue("uv_vis_band_gap_tauc" in reloaded.state.value.bookmarkedVideoIds)

        reloaded.toggleWatched("getting_started_labrac")
        assertFalse("getting_started_labrac" in reloaded.state.value.watchedVideoIds)
    }
}
