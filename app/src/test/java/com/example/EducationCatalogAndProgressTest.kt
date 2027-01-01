package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.ui.education.CoursePackManager
import com.example.ui.education.EducationCatalog
import com.example.ui.education.EducationProgressStore
import com.example.ui.education.InstalledCoursePack
import com.example.ui.education.LessonItem
import com.example.ui.education.isSafeHttpUrl
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
class EducationCatalogAndProgressTest {

    @Test
    fun catalog_hasTenExpectedEnglishCoursesWithBlankPlaceholderUrls() {
        val courses = EducationCatalog.courses
        assertEquals(10, courses.size)
        val expectedIds = listOf(
            "excel_fundamentals",
            "google_search",
            "scopus_wos",
            "originpro_basics",
            "mestrenova_nmr",
            "mendeley_ref",
            "highscore_xrd",
            "thesis_writing",
            "solution_prep",
            "reading_papers"
        )
        assertEquals(expectedIds, courses.map { it.id })
        courses.forEach { course ->
            when (course.id) {
                "excel_fundamentals" -> {
                    assertEquals(
                        "https://u.pcloud.link/publink/show?code=XZAvPeJZSWKC9Ly6L1mcmtGGsrfy453LYksA7fAXzFPAUCqUT3GR",
                        course.downloadPageUrl
                    )
                    assertTrue(isSafeHttpUrl(course.downloadPageUrl))
                    assertTrue(course.isSilentVideo)
                    assertFalse(course.isComingSoon)
                    assertEquals(9, course.expectedLessonCount)
                    assertEquals("Silent Video • CC EN & فارسی", course.languageBadge)
                }
                "solution_prep" -> {
                    assertEquals("Solution Prep", course.shortTitle)
                    assertEquals("Laboratory Solution Preparation", course.title)
                    assertEquals(
                        "https://u.pcloud.link/publink/show?code=XZI8weJZ9KDoV0lpA0fJbtHacD4wKQD6XzOsWgjxXeySdcIYs90y",
                        course.downloadPageUrl
                    )
                    assertTrue(isSafeHttpUrl(course.downloadPageUrl))
                    assertTrue(course.isSilentVideo)
                    assertFalse(course.isComingSoon)
                    assertEquals(9, course.expectedLessonCount)
                    assertEquals("mahlul_sazi", course.packFolderName)
                    assertEquals("Silent Video • CC EN & فارسی", course.languageBadge)
                }
                else -> {
                    assertTrue("Course ${course.id} must have a blank placeholder downloadPageUrl", course.downloadPageUrl.isBlank())
                    assertEquals("Persian Audio • EN Subtitles", course.languageBadge)
                }
            }
            assertTrue("Course ${course.id} title should not be blank", course.title.isNotBlank())
            assertTrue("Course ${course.id} subtitle should not be blank", course.subtitle.isNotBlank())
            assertNotNull(EducationCatalog.findCourseById(course.id))
        }
        val nmr = EducationCatalog.findCourseById("mestrenova_nmr")!!
        assertTrue("NMR course subtitle must use Unicode superscripts", nmr.subtitle.contains("¹H/¹³C"))
    }

    @Test
    fun subtitleParser_parsesSrtAndVttAndFindsActiveCue() {
        val srt = """
            1
            00:00:01,000 --> 00:00:03,500
            Welcome to <i>LabRAC</i>.
            Let's calibrate the axis.

            2
            00:00:05,000 --> 00:00:08,250
            Set left and right bounds.
        """.trimIndent()

        val srtCues = CoursePackManager.parseSubtitles(srt)
        assertEquals(2, srtCues.size)
        assertEquals("Welcome to LabRAC.\nLet's calibrate the axis.", srtCues[0].text)
        assertEquals(srtCues[0].text, CoursePackManager.findActiveSubtitleCue(srtCues, 2_000L))
        assertNull(CoursePackManager.findActiveSubtitleCue(srtCues, 4_000L))
        assertEquals("Set left and right bounds.", CoursePackManager.findActiveSubtitleCue(srtCues, 6_000L))

        val vtt = """
            WEBVTT

            00:00.500 --> 00:02.000
            Intro cue
        """.trimIndent()
        val vttCues = CoursePackManager.parseSubtitles(vtt)
        assertEquals(1, vttCues.size)
        assertEquals(500L, vttCues[0].startMs)
        assertEquals("Intro cue", vttCues[0].text)
    }

    @Test
    fun discoverLessons_pairsVideosWithMatchingEnglishSubtitles() {
        val tempDir = Files.createTempDirectory("labrac_pack_test").toFile()
        try {
            File(tempDir, "01_getting_started.mp4").writeText("video1")
            File(tempDir, "01_getting_started.srt").writeText("sub1")
            File(tempDir, "02_formulas.mp4").writeText("video2")
            File(tempDir, "02_formulas.en.vtt").writeText("sub2")

            val lessons = CoursePackManager.discoverLessons("excel_fundamentals", tempDir)
            assertEquals(2, lessons.size)
            assertEquals(1, lessons[0].order)
            assertEquals("01_getting_started.srt", lessons[0].subtitleFileName)
            assertEquals(2, lessons[1].order)
            assertEquals("02_formulas.en.vtt", lessons[1].subtitleFileName)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun urlHelper_validatesHttpSchemesOnly() {
        assertTrue(isSafeHttpUrl("https://example.com/pack.zip"))
        assertTrue(isSafeHttpUrl("http://example.com/course"))
        assertFalse(isSafeHttpUrl(""))
        assertFalse(isSafeHttpUrl("javascript:alert(1)"))
        assertFalse(isSafeHttpUrl("file:///sdcard/pack.zip"))
    }

    @Test
    fun progressStore_persistsWatchedLessonsAndInstalledPacksAcrossReloads() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val packDir = File(context.filesDir, "education_packs/excel_fundamentals").apply { mkdirs() }
        val store = EducationProgressStore(context)

        val pack = InstalledCoursePack(
            courseId = "excel_fundamentals",
            directoryPath = packDir.absolutePath,
            lessons = listOf(
                LessonItem(
                    id = "excel_fundamentals_lesson_1",
                    order = 1,
                    title = "Intro",
                    videoFileName = "01.mp4",
                    subtitleFileName = "01.srt"
                )
            ),
            importedAtMs = 1234L
        )

        store.saveInstalledPack(pack)
        store.markWatched("excel_fundamentals_lesson_1")
        store.setPreferredSubtitleLang("fa")

        val reloaded = EducationProgressStore(context)
        assertTrue(reloaded.state.value.installedPacks.containsKey("excel_fundamentals"))
        assertTrue("excel_fundamentals_lesson_1" in reloaded.state.value.watchedLessonIds)
        assertEquals("fa", reloaded.state.value.preferredSubtitleLang)

        reloaded.removeInstalledPack("excel_fundamentals")
        assertFalse(reloaded.state.value.installedPacks.containsKey("excel_fundamentals"))
        assertFalse("excel_fundamentals_lesson_1" in reloaded.state.value.watchedLessonIds)
        packDir.deleteRecursively()
        Unit
    }

    @Test
    fun subtitleAppearance_defaultsOpacityAndPersistenceWork() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val defaults = com.example.ui.education.SubtitleAppearance.DEFAULT

        assertEquals(0xFFFFFFFF.toInt(), defaults.textColorArgb)
        assertEquals(35, defaults.bgOpacityPercent)
        assertEquals(0x59000000, defaults.computedBgArgb)
        assertEquals(com.example.ui.education.SubtitleEdgeStyle.OUTLINE, defaults.edgeStyle)
        assertEquals(1.0f, defaults.fontSizeScale, 1e-4f)
        assertEquals(0.86f, defaults.subtitleYFraction, 1e-4f)

        val defaultStyle = defaults.toCaptionStyleCompat()
        assertEquals(androidx.media3.ui.CaptionStyleCompat.EDGE_TYPE_OUTLINE, defaultStyle.edgeType)
        assertEquals(0xCC000000.toInt(), defaultStyle.edgeColor)

        val transparent = defaults.copy(bgOpacityPercent = 0)
        assertEquals(android.graphics.Color.TRANSPARENT, transparent.computedBgArgb)

        val custom = com.example.ui.education.SubtitleAppearance(
            textColorArgb = 0xFFFFE082.toInt(),
            bgColorArgb = 0xFF0D1B2A.toInt(),
            bgOpacityPercent = 100,
            edgeStyle = com.example.ui.education.SubtitleEdgeStyle.DROP_SHADOW,
            fontSizeScale = 1.25f,
            subtitleYFraction = 0.14f
        )
        assertEquals(0xFF0D1B2A.toInt(), custom.computedBgArgb)
        assertEquals(
            androidx.media3.ui.CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW,
            custom.toCaptionStyleCompat().edgeType
        )
        assertEquals(
            androidx.media3.ui.CaptionStyleCompat.EDGE_TYPE_NONE,
            custom.copy(edgeStyle = com.example.ui.education.SubtitleEdgeStyle.BOX).toCaptionStyleCompat().edgeType
        )

        com.example.ui.education.SubtitleAppearanceStore.save(context, custom)
        assertEquals(custom, com.example.ui.education.SubtitleAppearanceStore.load(context))

        com.example.ui.education.SubtitleAppearanceStore.save(context, custom.copy(subtitleYFraction = 2.0f, fontSizeScale = 5.0f))
        val clampedHigh = com.example.ui.education.SubtitleAppearanceStore.load(context)
        assertEquals(0.92f, clampedHigh.subtitleYFraction, 1e-4f)
        assertEquals(1.4f, clampedHigh.fontSizeScale, 1e-4f)

        com.example.ui.education.SubtitleAppearanceStore.save(context, custom.copy(subtitleYFraction = -0.5f, fontSizeScale = 0.2f))
        val clampedLow = com.example.ui.education.SubtitleAppearanceStore.load(context)
        assertEquals(0.06f, clampedLow.subtitleYFraction, 1e-4f)
        assertEquals(0.8f, clampedLow.fontSizeScale, 1e-4f)

        com.example.ui.education.SubtitleAppearanceStore.save(context, defaults)
        assertEquals(defaults, com.example.ui.education.SubtitleAppearanceStore.load(context))
    }
}
