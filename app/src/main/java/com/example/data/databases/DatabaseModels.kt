package com.example.data.databases

import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

enum class DatabaseCategory(val displayName: String) {
    Spectroscopy("Spectroscopy"),
    Properties("Properties"),
    Synthesis("Synthesis"),
    Crystallography("Crystallography"),
    Materials("Materials"),
    SafetySds("Safety & SDS")
}

enum class DatabaseAccessType(val label: String) {
    OPEN("Open"),
    FREE_ACCOUNT("Free Account")
}

data class ChemicalDatabaseItem(
    val id: String,
    val name: String,
    val description: String,
    val category: DatabaseCategory,
    val supportTags: List<String>,
    val searchUrlTemplate: String, // E.g., "https://pubchem.ncbi.nlm.nih.gov/#query=%s" or "" if unsupported
    val mainUrl: String,
    val accessType: DatabaseAccessType = DatabaseAccessType.OPEN,
    val isCustom: Boolean = false
) {
    val supportsDirectSearch: Boolean
        get() = searchUrlTemplate.contains("%s")

    val domain: String
        get() = extractDatabaseDomain(mainUrl)

    fun buildDirectSearchUrl(query: String): String? {
        if (!supportsDirectSearch) return null
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return null
        val encoded = URLEncoder.encode(trimmed, StandardCharsets.UTF_8.name())
            .replace("+", "%20")
        return searchUrlTemplate.replace("%s", encoded).takeIf { isValidHttpUrl(it) }
    }
}

/**
 * Extracts a clean display hostname (without scheme, path, or leading "www.").
 */
fun extractDatabaseDomain(url: String): String {
    return runCatching {
        val uri = URI(url.trim())
        val host = uri.host?.lowercase() ?: return@runCatching url.trim()
        host.removePrefix("www.")
    }.getOrDefault(url.trim())
}

/**
 * Ensures only safe http/https URLs with a non-blank host are saved or launched externally.
 */
fun isValidHttpUrl(rawUrl: String): Boolean {
    return runCatching {
        val uri = URI(rawUrl.trim())
        val scheme = uri.scheme?.lowercase()
        (scheme == "http" || scheme == "https") && !uri.host.isNullOrBlank()
    }.getOrDefault(false)
}

/**
 * Normalizes a user-entered URL by prepending https:// when no scheme is supplied.
 */
fun normalizeDatabaseUrl(rawUrl: String): String {
    val trimmed = rawUrl.trim()
    if (trimmed.isEmpty()) return ""
    return if (trimmed.contains("://")) trimmed else "https://$trimmed"
}
