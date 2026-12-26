package com.example.ui.safety.sds

import android.content.Context
import android.util.Log
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

data class SdsExtractedMetadata(
    val chemicalName: String,
    val casNumber: String? = null,
    val signalWord: String? = null,
    val extractedFromPdfText: Boolean = false
)

/**
 * Extracts chemical/product name, primary CAS Registry Number, and GHS signal word
 * directly from Pages 1-3 of standard GHS 16-section SDS PDFs via PdfBox-Android.
 */
class SdsPdfMetadataExtractor(context: Context) {

    init {
        try {
            PDFBoxResourceLoader.init(context.applicationContext)
        } catch (t: Throwable) {
            Log.w(TAG, "PDFBoxResourceLoader init warning: ${t.message}")
        }
    }

    suspend fun extract(file: File, originalFileName: String = file.name): SdsExtractedMetadata =
        withContext(Dispatchers.IO) {
            if (!file.exists() || file.length() == 0L) {
                return@withContext fallbackFromFileName(originalFileName)
            }

            val pagesText = try {
                PDDocument.load(file).use { document ->
                    if (document.isEncrypted || document.numberOfPages <= 0) {
                        ""
                    } else {
                        val endPage = minOf(3, document.numberOfPages)
                        PDFTextStripper().apply {
                            sortByPosition = true
                            startPage = 1
                            this.endPage = endPage
                        }.getText(document)
                    }
                }
            } catch (t: Throwable) {
                Log.w(TAG, "Failed reading PDF text from ${file.name}: ${t.message}")
                ""
            }

            extractMetadataFromPagesText(pagesText, originalFileName)
        }

    companion object {
        private const val TAG = "SdsPdfMetadataExtractor"

        private val CAS_REGEX = Regex("""\b(\d{2,7}-\d{2}-\d)\b""")
        private val CAS_LABEL_REGEX = Regex(
            """(?i)\b(?:cas[\s.\-:#]*(?:no\.?|number|rn|#)?|casrn)\b"""
        )

        private val SECTION_1_HEADER_REGEX = Regex(
            """(?im)^\s*(?:section\s*1\b|1\.\s*(?:product\s+)?identification\b)"""
        )
        private val SECTION_2_HEADER_REGEX = Regex(
            """(?im)^\s*(?:section\s*2\b|2\.\s*hazards?\s*\(s\)?\s*identification\b|2\.\s*hazards?\s+identification\b)"""
        )
        private val SECTION_3_HEADER_REGEX = Regex(
            """(?im)^\s*(?:section\s*3\b|3\.\s*composition(?:/|\s+))"""
        )
        private val SECTION_4_HEADER_REGEX = Regex(
            """(?im)^\s*(?:section\s*4\b|4\.\s*first[- ]aid\b)"""
        )

        private val PRODUCT_NAME_LABEL_REGEXES = listOf(
            Regex("""(?i)^(?:1\.1\.?\s*)?(?:product\s+name|chemical\s+name|substance\s+name|material\s+name|trade\s+name|product\s+description|name\s+of\s+(?:the\s+)?(?:substance|product))\b\s*[:\-–—]?\s*(.*)$"""),
            Regex("""(?i)^(?:1\.1\.?\s*)?product\s+identifier(?:\(s\)|s)?\b\s*[:\-–—]?\s*(.*)$""")
        )

        private val SECTION_1_STOP_OR_NON_VALUE_LABEL_REGEX = Regex(
            """(?i)^(?:1\.[2-9]|section\s*2\b|product\s+(?:number|no\.?|code|form|type|use)|cat(?:alog)?\.?\s*(?:no\.?|number|#)|sku\b|brand\b|cas[\s.\-:#]|ec[\s.\-:#]|index[\s.\-:#]|reach\b|synonyms?\b|recommended\s+use|uses\s+advised|relevant\s+identified|details\s+of\s+the\s+supplier|company\b|manufacturer\b|emergency\s+telephone|formula\b|molecular\s+(?:weight|formula)|(?:product|chemical|substance|material|trade)\s+(?:name|description|identifier))\b"""
        )

        private val BOILERPLATE_VALUES = setOf(
            "substance", "mixture", "preparation", "solid", "liquid", "gas",
            "not applicable", "n/a", "na", "none", "unknown", "see section 3",
            "safety data sheet", "material safety data sheet", "sds", "msds",
            "laboratory chemicals", "laboratory chemical"
        )

        private val SIGNAL_WORD_LINE_REGEX = Regex(
            """(?i)\bsignal\s*word\b\s*[:\-–—]?\s*(.*)$"""
        )

        fun extractMetadataFromPagesText(
            pagesText: String,
            fallbackFileName: String
        ): SdsExtractedMetadata {
            val normalizedText = pagesText
                .replace("\u00A0", " ")
                .replace("\r\n", "\n")
                .replace('\r', '\n')

            if (normalizedText.isBlank() || normalizedText.trim().length < 15) {
                return fallbackFromFileName(fallbackFileName)
            }

            val section1Text = extractSectionWindow(
                text = normalizedText,
                startRegex = SECTION_1_HEADER_REGEX,
                endRegex = SECTION_2_HEADER_REGEX,
                fallbackMaxLines = 90
            )
            val section2Text = extractSectionWindow(
                text = normalizedText,
                startRegex = SECTION_2_HEADER_REGEX,
                endRegex = SECTION_3_HEADER_REGEX,
                fallbackMaxLines = 0
            )
            val section3Text = extractSectionWindow(
                text = normalizedText,
                startRegex = SECTION_3_HEADER_REGEX,
                endRegex = SECTION_4_HEADER_REGEX,
                fallbackMaxLines = 0
            )

            val extractedName = extractChemicalName(section1Text)
                ?: extractChemicalName(normalizedText.lines().take(100).joinToString("\n"))

            val cleanedName = extractedName
                ?.let { cleanExtractedProductName(it) }
                ?.takeIf { it.isNotBlank() && it.lowercase(Locale.ROOT) !in BOILERPLATE_VALUES }

            val casNumber = extractCasNumber(section1Text)
                ?: extractCasNumber(section3Text)
                ?: extractCasNumber(normalizedText)

            val signalWord = extractSignalWord(section2Text.ifBlank { normalizedText })

            val finalName = cleanedName ?: FileNameUtils.sanitizeFallbackTitle(fallbackFileName)
            return SdsExtractedMetadata(
                chemicalName = finalName,
                casNumber = casNumber,
                signalWord = signalWord,
                extractedFromPdfText = true
            )
        }

        fun fallbackFromFileName(fileName: String): SdsExtractedMetadata {
            return SdsExtractedMetadata(
                chemicalName = FileNameUtils.sanitizeFallbackTitle(fileName),
                casNumber = null,
                signalWord = null,
                extractedFromPdfText = false
            )
        }

        private fun extractSectionWindow(
            text: String,
            startRegex: Regex,
            endRegex: Regex,
            fallbackMaxLines: Int
        ): String {
            val startMatch = startRegex.find(text)
            if (startMatch == null) {
                return if (fallbackMaxLines > 0) {
                    text.lines().take(fallbackMaxLines).joinToString("\n")
                } else {
                    ""
                }
            }
            val startIndex = startMatch.range.first
            val endMatch = endRegex.find(text, startIndex = (startMatch.range.last + 1).coerceAtMost(text.length))
            val endIndex = endMatch?.range?.first ?: text.length
            return if (endIndex > startIndex) text.substring(startIndex, endIndex) else ""
        }

        private fun extractChemicalName(sectionText: String): String? {
            if (sectionText.isBlank()) return null
            val lines = sectionText.lines().map { it.trim() }

            for (regex in PRODUCT_NAME_LABEL_REGEXES) {
                for (i in lines.indices) {
                    val line = lines[i]
                    if (line.isBlank()) continue
                    val match = regex.find(line) ?: continue
                    val sameLineValue = match.groupValues.getOrNull(1)?.trim().orEmpty()
                    if (isPlausibleProductValue(sameLineValue)) {
                        return sameLineValue
                    }

                    // Check next 1-2 lines for tabular / next-line layout
                    for (offset in 1..2) {
                        val nextIdx = i + offset
                        if (nextIdx >= lines.size) break
                        val nextLine = lines[nextIdx]
                        if (nextLine.isBlank()) continue
                        if (SECTION_1_STOP_OR_NON_VALUE_LABEL_REGEX.containsMatchIn(nextLine)) {
                            break
                        }
                        if (isPlausibleProductValue(nextLine)) {
                            return nextLine
                        }
                    }
                }
            }
            return null
        }

        private fun isPlausibleProductValue(candidate: String): Boolean {
            val trimmed = candidate.trim().trim(':', '-', '–', '—', '•', '|').trim()
            if (trimmed.length < 2 || trimmed.length > 140) return false
            val lower = trimmed.lowercase(Locale.ROOT)
            if (lower in BOILERPLATE_VALUES) return false
            if (SECTION_1_STOP_OR_NON_VALUE_LABEL_REGEX.containsMatchIn(trimmed)) return false
            if (trimmed.all { it.isDigit() || it == '-' || it == '.' || it == '/' }) return false
            if (CAS_REGEX.matches(trimmed)) return false
            return trimmed.any { it.isLetter() }
        }

        internal fun cleanExtractedProductName(raw: String): String {
            var cleaned = raw
                .replace("\u2122", "") // ™
                .replace("\u00AE", "") // ®
                .replace("\u00A9", "") // ©
                .replace(Regex("""\s+"""), " ")
                .trim()
                .trim(':', '-', '–', '—', ';', ',', '.', '|')
                .trim()

            // Remove bracketed/parenthesized catalog or SKU references e.g. (Cat. No. A18-4) or [179124]
            cleaned = cleaned.replace(
                Regex("""(?i)\s*[\(\[]\s*(?:cat\.?\s*no\.?|sku|product\s*(?:no\.?|code)|sds|msds|en|us)[^)\]]*[\)\]]"""),
                ""
            ).trim()

            // Iteratively strip trailing catalog codes, purity expressions, and grade/SDS suffixes
            val trailingSuffixPatterns = listOf(
                Regex("""(?i)(?:,|\s)+\b(?:safety\s+data\s+sheet|material\s+safety\s+data\s+sheet|m?sds)\b\s*$"""),
                Regex("""(?i)(?:,|\s)+\b(?:en|us|en[_-]us|uk|de)\b\s*$"""),
                Regex("""(?i)(?:,|\s)+(?:optima\s+grade|optima|acs\s+reagent|acs\s+grade|certified\s+acs|hplc\s+grade|lc[\-/]?ms\s+grade|gc\s+grade|spectroscopic\s+grade|analytical\s+grade|reagent\s+grade|laboratory\s+grade|technical\s+grade|usp\s+grade|nf\s+grade|molecular\s+biology\s+grade|tracemetal\s+grade|traceselect|bioreagent|chromasolv|lichrosolv|omnisolv|emparta|emsure|for\s+analysis|for\s+hplc|for\s+spectroscopy|for\s+synthesis|reagentplus|puriss\.?(?:\s+p\.a\.)?|anhydrous)\b\s*$"""),
                Regex("""(?i)(?:,|\s)+(?:>=|>|<=|<|≥|≤|~)?\s*\d{1,3}(?:\.\d+)?\s*%\s*(?:\([wv]/[wv]\))?\s*$"""),
                Regex("""(?i)(?:,|\s)+\b(?:cat\.?\s*no\.?|sku|item)\b[:\s#\-]*[A-Z0-9\-]+\s*$"""),
                Regex("""(?:,|\s*\-|\s+)\b[A-Z]{0,3}\d{4,}[A-Z0-9\-]*\s*$""")
            )

            var changed = true
            while (changed) {
                changed = false
                val before = cleaned
                for (pattern in trailingSuffixPatterns) {
                    cleaned = pattern.replace(cleaned, "").trim().trimEnd(',', ';', '-', '–', '—').trim()
                }
                if (cleaned != before) changed = true
            }

            // Strip any trailing standalone "(ACS)" or "(HPLC)" parentheticals left over
            cleaned = cleaned.replace(
                Regex("""(?i)\s*\(\s*(?:acs|hplc|lc-ms|gc|usp|reagent|grade)\s*\)\s*$"""),
                ""
            ).trim()

            return FileNameUtils.toCleanChemicalTitleCase(cleaned)
        }

        private fun extractCasNumber(text: String): String? {
            if (text.isBlank()) return null
            val lines = text.lines()
            val candidates = mutableListOf<String>()

            for (i in lines.indices) {
                val line = lines[i]
                if (!CAS_LABEL_REGEX.containsMatchIn(line)) continue

                // Look on same line and next 2 lines (handles tabular headers & wrapped values)
                for (offset in 0..2) {
                    val idx = i + offset
                    if (idx >= lines.size) break
                    val targetLine = lines[idx]
                    val matches = CAS_REGEX.findAll(targetLine).map { it.groupValues[1] }.toList()
                    if (matches.isNotEmpty()) {
                        candidates.addAll(matches)
                        break
                    }
                }
            }

            if (candidates.isEmpty()) return null
            return candidates.firstOrNull { isValidCasChecksum(it) } ?: candidates.first()
        }

        internal fun isValidCasChecksum(cas: String): Boolean {
            val digits = cas.filter { it.isDigit() }
            if (digits.length < 5) return false
            val checkDigit = digits.last().digitToInt()
            var sum = 0
            var weight = 1
            for (i in digits.length - 2 downTo 0) {
                sum += digits[i].digitToInt() * weight
                weight++
            }
            return (sum % 10) == checkDigit
        }

        private fun extractSignalWord(section2Text: String): String? {
            if (section2Text.isBlank()) return null
            val lines = section2Text.lines()
            for (i in lines.indices) {
                val line = lines[i]
                val match = SIGNAL_WORD_LINE_REGEX.find(line) ?: continue
                val sameLine = match.groupValues.getOrNull(1)?.trim().orEmpty()
                val combined = buildString {
                    append(sameLine)
                    if (sameLine.isBlank() && i + 1 < lines.size) {
                        append(' ').append(lines[i + 1].trim())
                    }
                }.lowercase(Locale.ROOT)

                if (combined.contains("no signal word") || combined.contains("none")) {
                    return null
                }
                if (Regex("""\bdanger\b""").containsMatchIn(combined)) return "Danger"
                if (Regex("""\bwarning\b""").containsMatchIn(combined)) return "Warning"
            }
            return null
        }
    }
}
