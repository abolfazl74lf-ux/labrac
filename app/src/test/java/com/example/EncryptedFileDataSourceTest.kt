package com.example

import com.example.ui.education.AesCtrRandomAccessDecryptor
import com.example.ui.education.CoursePackImporter
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.Random
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

class EncryptedFileDataSourceTest {

    private fun encryptAesCtr(plaintext: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/CTR/NoPadding").apply {
            init(
                Cipher.ENCRYPT_MODE,
                SecretKeySpec(AesCtrRandomAccessDecryptor.DEFAULT_KEY_BYTES, "AES"),
                IvParameterSpec(AesCtrRandomAccessDecryptor.DEFAULT_IV_BYTES)
            )
        }
        return cipher.doFinal(plaintext)
    }

    @Test
    fun randomAccessDecryptor_decryptsExactBytesAtArbitraryOffsets() {
        val totalSize = 140_000
        val plaintext = ByteArray(totalSize)
        Random(42L).nextBytes(plaintext)
        val ciphertext = encryptAesCtr(plaintext)

        val tempFile = Files.createTempFile("labrac_aes_ctr_test", ".enc").toFile()
        try {
            tempFile.writeBytes(ciphertext)
            val offsets = listOf(0, 17, 1024, 65539)
            val chunkSizes = listOf(1, 15, 16, 37, 4096, 70_000)

            for (offset in offsets) {
                for (chunkSize in chunkSizes) {
                    AesCtrRandomAccessDecryptor(tempFile).use { decryptor ->
                        decryptor.open(offset.toLong())
                        val remaining = totalSize - offset
                        val toRead = minOf(chunkSize, remaining)
                        val actual = ByteArray(toRead)
                        var totalRead = 0
                        while (totalRead < toRead) {
                            val n = decryptor.read(actual, totalRead, toRead - totalRead)
                            assertTrue("Unexpected EOF at offset=$offset totalRead=$totalRead", n > 0)
                            totalRead += n
                        }
                        val expected = plaintext.copyOfRange(offset, offset + toRead)
                        assertArrayEquals(
                            "Mismatch at offset=$offset chunkSize=$chunkSize",
                            expected,
                            actual
                        )
                    }
                }
            }

            // Verify exact EOF behavior at end of file
            AesCtrRandomAccessDecryptor(tempFile).use { decryptor ->
                decryptor.open(totalSize.toLong())
                val buf = ByteArray(32)
                assertEquals(-1, decryptor.read(buf, 0, buf.size))
            }
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun computeCounterIv_carriesAcrossBigEndianByteBoundaries() {
        val base = ByteArray(16) { 0 }
        base[15] = 0xFE.toByte()
        base[14] = 0xFF.toByte()

        val advanced = AesCtrRandomAccessDecryptor.computeCounterIv(base, 5L)
        assertEquals(0x01.toByte(), advanced[13])
        assertEquals(0x00.toByte(), advanced[14])
        assertEquals(0x03.toByte(), advanced[15])
    }

    @Test
    fun importer_ordersExcelLessonsPairsBilingualVttAndHandlesMissingEnOnLesson09() {
        val tempDir = Files.createTempDirectory("labrac_excel_zip_test").toFile()
        try {
            val nested = File(tempDir, "excel").apply { mkdirs() }
            // Create out-of-order files to verify numeric sorting
            listOf(9, 2, 1, 7, 4, 8, 3, 6, 5).forEach { num ->
                val padded = String.format("%02d", num)
                File(nested, "excel_lesson_${padded}.enc").writeBytes(byteArrayOf(1, 2, 3))
                File(nested, "excel_lesson_${padded}_fa.vtt").writeText("WEBVTT\n\n00:00.000 --> 00:01.000\nسلام")
                if (num != 9) {
                    File(nested, "excel_lesson_${padded}_en.vtt").writeText("WEBVTT\n\n00:00.000 --> 00:01.000\nHello")
                }
            }

            val lessons = CoursePackImporter.buildOrderedLessons("excel_fundamentals", tempDir)
            assertEquals(9, lessons.size)
            assertEquals((1..9).toList(), lessons.map { it.order })

            assertEquals("Importing Data", lessons[0].title)
            assertEquals("وارد کردن دیتا", lessons[0].persianTitle)
            assertNotNull(lessons[0].effectiveEnSubtitle)
            assertNotNull(lessons[0].effectiveFaSubtitle)
            assertTrue(lessons[0].isEncrypted)

            assertEquals("Double Y-Axis Chart", lessons[4].title)
            assertEquals("نمودار دابل وای", lessons[4].persianTitle)

            // Lesson 09 has Persian subtitle only (EN gracefully null)
            assertEquals("Exporting High-Quality Output", lessons[8].title)
            assertEquals("گرفتن خروجی", lessons[8].persianTitle)
            assertNull(lessons[8].effectiveEnSubtitle)
            assertNotNull(lessons[8].effectiveFaSubtitle)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun importer_resolvesCuratedEnglishTitlesForMahlulSazi() {
        val tempDir = Files.createTempDirectory("labrac_mahlul_zip_test").toFile()
        try {
            val expectedTitles = listOf(
                "Preparing Solutions",
                "Solubility",
                "Molarity vs. Molality",
                "Percent Concentration",
                "Normality",
                "Dilution Factor Method",
                "Mixing Parts or Volumes",
                "Serial Dilution & Calculations",
                "Solution Stoichiometry"
            )
            (1..9).reversed().forEach { num ->
                val padded = String.format("%02d", num)
                File(tempDir, "mahlul_lesson_${padded}.enc").writeBytes(byteArrayOf(1, 2, 3))
                File(tempDir, "mahlul_lesson_${padded}_en.vtt").writeText("WEBVTT")
                File(tempDir, "mahlul_lesson_${padded}_fa.vtt").writeText("WEBVTT")
            }

            val lessons = CoursePackImporter.buildOrderedLessons("mahlul_sazi", tempDir)
            assertEquals(9, lessons.size)
            assertEquals((1..9).toList(), lessons.map { it.order })
            assertEquals(expectedTitles, lessons.map { it.title })
            lessons.forEach { lesson ->
                assertNull("No unrequested Persian title fallback expected", lesson.persianTitle)
                assertNotNull(lesson.effectiveEnSubtitle)
                assertNotNull(lesson.effectiveFaSubtitle)
            }
            assertTrue(CoursePackImporter.isRawMahlulFallbackTitle("Mahlul Lesson 01"))
            assertTrue(CoursePackImporter.isRawMahlulFallbackTitle("mahlul_lesson_09"))
            assertFalse(CoursePackImporter.isRawMahlulFallbackTitle("Preparing Solutions"))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun importer_genericFallbackWorksForFutureCourses() {
        val tempDir = Files.createTempDirectory("labrac_origin_zip_test").toFile()
        try {
            File(tempDir, "01_peak_fitting.enc").writeBytes(byteArrayOf(1))
            File(tempDir, "01_peak_fitting_en.vtt").writeText("WEBVTT")
            File(tempDir, "02.enc").writeBytes(byteArrayOf(2))
            File(tempDir, "02_fa.vtt").writeText("WEBVTT")

            val lessons = CoursePackImporter.buildOrderedLessons("originpro_basics", tempDir)
            assertEquals(2, lessons.size)
            assertEquals(1, lessons[0].order)
            assertNotNull(lessons[0].effectiveEnSubtitle)
            assertNull(lessons[0].effectiveFaSubtitle)
            assertEquals(2, lessons[1].order)
            assertNull(lessons[1].effectiveEnSubtitle)
            assertNotNull(lessons[1].effectiveFaSubtitle)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun importer_blocksZipSlipPaths() {
        val tempDir = Files.createTempDirectory("labrac_zipslip_test").toFile()
        try {
            assertTrue(CoursePackImporter.isSafeZipEntryPath(tempDir, "excel_lesson_01.enc"))
            assertTrue(CoursePackImporter.isSafeZipEntryPath(tempDir, "excel/excel_lesson_01_en.vtt"))
            assertFalse(CoursePackImporter.isSafeZipEntryPath(tempDir, "../evil.enc"))
            assertFalse(CoursePackImporter.isSafeZipEntryPath(tempDir, "excel/../../escape.vtt"))
            assertFalse(CoursePackImporter.isSafeZipEntryPath(tempDir, "..\\windows_slip.enc"))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun decryptor_seekReusesFileHandleAcrossForwardAndBackwardJumps() {
        val totalSize = 80_000
        val plaintext = ByteArray(totalSize)
        Random(99L).nextBytes(plaintext)
        val ciphertext = encryptAesCtr(plaintext)

        val tempFile = Files.createTempFile("labrac_seek_test", ".enc").toFile()
        try {
            tempFile.writeBytes(ciphertext)
            com.example.ui.education.AesCtrRandomAccessDecryptor(tempFile).use { decryptor ->
                decryptor.open(0L)
                val jumpOffsets = listOf(65_539, 17, 79_900, 0, 1024, 33_333)
                for (offset in jumpOffsets) {
                    decryptor.seek(offset.toLong())
                    val len = minOf(257, totalSize - offset)
                    val out = ByteArray(len)
                    val n = decryptor.read(out, 0, len)
                    assertEquals(len, n)
                    assertArrayEquals(
                        "Jump seek mismatch at offset=$offset",
                        plaintext.copyOfRange(offset, offset + len),
                        out
                    )
                }
            }
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun thumbnailExtractor_formatsDurationAndSanitizesCacheKeys() {
        assertEquals("00:00", com.example.ui.education.EncryptedThumbnailExtractor.formatDurationMs(0L))
        assertEquals("03:45", com.example.ui.education.EncryptedThumbnailExtractor.formatDurationMs(225_000L))
        assertEquals("1:02:05", com.example.ui.education.EncryptedThumbnailExtractor.formatDurationMs(3_725_000L))
        assertEquals(
            "excel_fundamentals_excel_lesson_01",
            com.example.ui.education.EncryptedThumbnailExtractor.buildCacheKey("excel_fundamentals", "excel_lesson_01")
        )
        assertEquals(
            "course____evil_id",
            com.example.ui.education.EncryptedThumbnailExtractor.buildCacheKey("course", "../evil/id")
        )
    }
}
