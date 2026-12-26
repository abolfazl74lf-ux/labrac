package com.example.ui.safety.sds

import java.io.File
import java.util.Locale

object FileNameUtils {

    private val CAS_ONLY_REGEX = Regex("""^\d{2,7}-\d{2}-\d$""")

    private val SANITIZE_NOISE_PATTERNS = listOf(
        Regex("""(?i)\b(?:safety\s+data\s+sheet|material\s+safety\s+data\s+sheet|m?sds)\b"""),
        Regex("""(?i)\b(?:en[_ -]?us|en[_ -]?gb|en|us|uk|de|fr)\b$"""),
        Regex("""(?i)\b(?:optima\s+grade|optima|acs\s+reagent|acs\s+grade|certified\s+acs|hplc\s+grade|lc[\s/\-]?ms\s+grade|gc\s+grade|analytical\s+grade|reagent\s+grade|laboratory\s+grade|technical\s+grade|usp\s+grade|nf\s+grade|molecular\s+biology\s+grade|tracemetal\s+grade|traceselect|bioreagent|chromasolv|lichrosolv|omnisolv|emparta|emsure|grade)\b"""),
        Regex("""(?i)\b(?:cat\.?\s*no\.?|sku|item)\s*[A-Z0-9\-]*\b"""),
        Regex("""\b[A-Z]{0,3}\d{4,}[A-Z0-9]*\b""")
    )

    fun sanitizeFallbackTitle(fileName: String): String {
        val withoutExt = stripPdfExtension(fileName).trim()
        if (withoutExt.isBlank()) return "Untitled SDS"

        if (CAS_ONLY_REGEX.matches(withoutExt)) {
            return "CAS $withoutExt"
        }

        var working = withoutExt
            .replace(Regex("""(?i)[_-](?:en[_-]us|en[_-]gb|en|us|uk|de|fr)(?=$|[_-])"""), " ")
            .replace(Regex("""(?i)[_-]m?sds(?=$|[_-])"""), " ")
            .replace(Regex("""[_-]+"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()

        var changed = true
        while (changed) {
            changed = false
            val before = working
            for (pattern in SANITIZE_NOISE_PATTERNS) {
                working = pattern.replace(working, " ").replace(Regex("""\s+"""), " ").trim()
            }
            if (working != before) changed = true
        }

        val cleaned = working.trim(' ', '-', '_', '.', ',', ';')
        if (cleaned.isBlank()) {
            return toCleanChemicalTitleCase(withoutExt.replace(Regex("""[_-]+"""), " ").trim())
                .ifBlank { "Untitled SDS" }
        }
        return toCleanChemicalTitleCase(cleaned)
    }

    fun toCleanChemicalTitleCase(input: String): String {
        val trimmed = input.replace(Regex("""\s+"""), " ").trim()
        if (trimmed.isBlank()) return ""

        val letters = trimmed.filter { it.isLetter() }
        if (letters.isEmpty()) return trimmed

        val upperCount = letters.count { it.isUpperCase() }
        val lowerCount = letters.count { it.isLowerCase() }
        val isMostlyAllCaps = letters.length >= 3 && (upperCount.toDouble() / letters.length) >= 0.78
        val isAllLower = lowerCount == letters.length

        if (!isMostlyAllCaps && !isAllLower) {
            return trimmed
        }

        val lowercaseWords = setOf("of", "and", "in", "for", "with", "on", "to", "by")
        val tokens = trimmed.split(" ")
        return tokens.mapIndexed { index, token ->
            val lower = token.lowercase(Locale.ROOT)
            if (index > 0 && lower in lowercaseWords) {
                lower
            } else {
                titleCaseToken(lower)
            }
        }.joinToString(" ")
    }

    private fun titleCaseToken(lowerToken: String): String {
        val sb = StringBuilder(lowerToken.length)
        var capitalizeNext = true
        for (ch in lowerToken) {
            if (ch.isLetter()) {
                sb.append(if (capitalizeNext) ch.titlecaseChar() else ch)
                capitalizeNext = false
            } else {
                sb.append(ch)
                capitalizeNext = ch == '-' || ch == '/' || ch == '(' || ch == '[' || ch == ','
            }
        }
        return sb.toString()
    }

    fun generateFileNameFromTitle(title: String, directory: File): String {
        val sanitizedBase = title.trim()
            .replace(Regex("""[\\/:*?"<>|]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .removeSuffix(".pdf")
            .removeSuffix(".PDF")
            .ifBlank { "sds_document" }
            .take(80)

        var fileName = "$sanitizedBase.pdf"
        var counter = 1
        var targetFile = File(directory, fileName)

        while (targetFile.exists()) {
            fileName = "$sanitizedBase ($counter).pdf"
            targetFile = File(directory, fileName)
            counter++
        }

        return fileName
    }

    fun sanitizeRename(newName: String): String {
        val sanitized = newName.trim()
            .replace(Regex("""[\\/:*?"<>|]"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim()
        if (!sanitized.lowercase(Locale.ROOT).endsWith(".pdf")) {
            return "$sanitized.pdf"
        }
        return sanitized
    }

    fun stripPdfExtension(name: String): String {
        return name.replace(Regex("""(?i)\.pdf$"""), "")
    }
}
