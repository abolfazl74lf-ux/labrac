package com.example.ui.references

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import org.json.JSONArray
import java.net.URLEncoder

/**
 * UI State holding individual query building components for the Visual Search Query Builder.
 */
data class PublisherSearchUiState(
    val keywords: String = "hydrogel",
    val isExactMatch: Boolean = false,
    val orTerm: String = "",
    val isOrActive: Boolean = false,
    val excludedTerm: String = "",
    val isExcludeActive: Boolean = false,
    val fileType: String = "pdf",
    val isFileTypeActive: Boolean = true,
    val selectedPublisher: AcademicPublisher = DefaultPublishers.scienceDirect,
    val searchRoutingMode: SearchRoutingMode = SearchRoutingMode.GOOGLE_SITE_SEARCH,
    val recentSearches: List<String> = emptyList()
)

/**
 * SharedPreferences-backed persistence helper for recent Publisher Search base queries.
 */
object PublisherSearchHistoryStore {
    const val PREFS_NAME = "publisher_search_prefs"
    const val KEY_RECENT_QUERIES = "publisher_search_recent_queries"
    const val MAX_RECENT_SEARCHES = 12

    fun mergeRecentQuery(
        existing: List<String>,
        rawQuery: String,
        maxSize: Int = MAX_RECENT_SEARCHES
    ): List<String> {
        val trimmed = rawQuery.trim()
        if (trimmed.isEmpty()) return existing
        val deduplicated = existing.filterNot { it.equals(trimmed, ignoreCase = true) }
        return (listOf(trimmed) + deduplicated).take(maxSize)
    }

    fun encodeToJson(queries: List<String>): String {
        val jsonArray = JSONArray()
        queries.forEach { jsonArray.put(it) }
        return jsonArray.toString()
    }

    fun decodeFromJson(rawJson: String?, maxSize: Int = MAX_RECENT_SEARCHES): List<String> {
        if (rawJson.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(rawJson)
            val result = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                val item = arr.optString(i, "").trim()
                if (item.isNotEmpty() && result.none { it.equals(item, ignoreCase = true) }) {
                    result.add(item)
                }
                if (result.size >= maxSize) break
            }
            result
        }.getOrDefault(emptyList())
    }

    fun load(context: Context): List<String> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return decodeFromJson(prefs.getString(KEY_RECENT_QUERIES, null))
    }

    fun save(context: Context, queries: List<String>) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_RECENT_QUERIES, encodeToJson(queries)).apply()
    }
}

/**
 * Derived output holding the generated search string, encoded URL, and English explanations.
 */
data class SearchQueryGeneratedOutput(
    val fullQueryString: String,
    val finalUrl: String,
    val bulletRules: List<String>,
    val summaryParagraph: String
) {
    // Backward-compatible accessors
    val persianBulletRules: List<String> get() = bulletRules
    val persianSummary: String get() = summaryParagraph
}

class PublisherSearchViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(PublisherSearchUiState())
    val uiState: StateFlow<PublisherSearchUiState> = _uiState.asStateFlow()

    /**
     * Dynamically combines query components into the final Google Dork string,
     * UTF-8 encoded URL, and human-readable English explanations.
     */
    val searchOutput: StateFlow<SearchQueryGeneratedOutput> = _uiState.map { state ->
        val rawQuery = buildSearchString(state)
        val url = buildTargetUrl(rawQuery, state)
        val (bullets, summary) = generateExplanation(state)

        SearchQueryGeneratedOutput(
            fullQueryString = rawQuery,
            finalUrl = url,
            bulletRules = bullets,
            summaryParagraph = summary
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SearchQueryGeneratedOutput(
            fullQueryString = "hydrogel site:www.sciencedirect.com filetype:pdf",
            finalUrl = "https://www.google.com/search?q=" + URLEncoder.encode("hydrogel site:www.sciencedirect.com filetype:pdf", "UTF-8"),
            bulletRules = listOf("Searching for: hydrogel", "Restricted exclusively to the domain: www.sciencedirect.com", "Filtering for downloadable PDF documents only."),
            summaryParagraph = "In summary: This query commands Google to find PDF documents exclusively from ScienceDirect, directly related to \"hydrogel\"."
        )
    )

    fun loadRecentSearches(context: Context) {
        val loaded = PublisherSearchHistoryStore.load(context)
        _uiState.value = _uiState.value.copy(recentSearches = loaded)
    }

    fun recordRecentSearch(context: Context, rawQuery: String = _uiState.value.keywords) {
        val updated = PublisherSearchHistoryStore.mergeRecentQuery(
            existing = _uiState.value.recentSearches,
            rawQuery = rawQuery
        )
        if (updated != _uiState.value.recentSearches) {
            _uiState.value = _uiState.value.copy(recentSearches = updated)
            PublisherSearchHistoryStore.save(context, updated)
        }
    }

    fun removeRecentSearch(context: Context, query: String) {
        val updated = _uiState.value.recentSearches.filterNot {
            it.equals(query, ignoreCase = true)
        }
        _uiState.value = _uiState.value.copy(recentSearches = updated)
        PublisherSearchHistoryStore.save(context, updated)
    }

    fun clearRecentSearches(context: Context) {
        if (_uiState.value.recentSearches.isEmpty()) return
        _uiState.value = _uiState.value.copy(recentSearches = emptyList())
        PublisherSearchHistoryStore.save(context, emptyList())
    }

    fun updateKeywords(newKeywords: String) {
        _uiState.value = _uiState.value.copy(keywords = newKeywords)
    }

    fun toggleExactMatch() {
        val current = _uiState.value.isExactMatch
        _uiState.value = _uiState.value.copy(isExactMatch = !current)
    }

    fun setExactMatch(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(isExactMatch = enabled)
    }

    fun toggleOrOperator() {
        val current = _uiState.value.isOrActive
        val newActive = !current
        val defaultOr = if (newActive && _uiState.value.orTerm.isBlank()) "polymer" else _uiState.value.orTerm
        _uiState.value = _uiState.value.copy(isOrActive = newActive, orTerm = defaultOr)
    }

    fun updateOrTerm(newOrTerm: String) {
        _uiState.value = _uiState.value.copy(orTerm = newOrTerm)
    }

    fun toggleExcludeOperator() {
        val current = _uiState.value.isExcludeActive
        val newActive = !current
        val defaultExclude = if (newActive && _uiState.value.excludedTerm.isBlank()) "review" else _uiState.value.excludedTerm
        _uiState.value = _uiState.value.copy(isExcludeActive = newActive, excludedTerm = defaultExclude)
    }

    fun updateExcludedTerm(newExcluded: String) {
        _uiState.value = _uiState.value.copy(excludedTerm = newExcluded)
    }

    fun toggleFileTypeOperator() {
        val current = _uiState.value.isFileTypeActive
        _uiState.value = _uiState.value.copy(isFileTypeActive = !current)
    }

    fun setFileType(type: String) {
        _uiState.value = _uiState.value.copy(fileType = type, isFileTypeActive = true)
    }

    fun selectPublisher(publisher: AcademicPublisher) {
        _uiState.value = _uiState.value.copy(selectedPublisher = publisher)
    }

    fun setRoutingMode(mode: SearchRoutingMode) {
        _uiState.value = _uiState.value.copy(searchRoutingMode = mode)
    }

    fun selectQuickTopic(topic: String) {
        _uiState.value = _uiState.value.copy(keywords = topic)
    }

    companion object {
        /**
         * Builds the Google Dork / search string.
         * CRITICAL: Does NOT wrap keywords in quotes unless isExactMatch is true.
         */
        fun buildSearchString(state: PublisherSearchUiState): String {
            val cleanKeyword = state.keywords.trim().ifBlank { "scientific research" }
            val queryParts = mutableListOf<String>()

            // 1. Base keyword (wrapped in quotes ONLY if isExactMatch is explicitly enabled)
            val baseTerm = if (state.isExactMatch) "\"$cleanKeyword\"" else cleanKeyword

            // 2. OR clause
            if (state.isOrActive && state.orTerm.trim().isNotBlank()) {
                val orWord = state.orTerm.trim()
                queryParts.add("$baseTerm OR $orWord")
            } else {
                queryParts.add(baseTerm)
            }

            // 3. Exclude clause (-word)
            if (state.isExcludeActive && state.excludedTerm.trim().isNotBlank()) {
                val cleanExclude = state.excludedTerm.trim().removePrefix("-")
                queryParts.add("-$cleanExclude")
            }

            // 4. Publisher Site Domain
            queryParts.add("site:${state.selectedPublisher.domain}")

            // 5. FileType filter
            if (state.isFileTypeActive && state.fileType.trim().isNotBlank()) {
                val cleanExt = state.fileType.trim().removePrefix(".")
                queryParts.add("filetype:$cleanExt")
            }

            return queryParts.joinToString(" ")
        }

        /**
         * Encodes the final search URL safely via UTF-8.
         */
        fun buildTargetUrl(fullQuery: String, state: PublisherSearchUiState): String {
            return when (state.searchRoutingMode) {
                SearchRoutingMode.GOOGLE_SITE_SEARCH -> {
                    val encoded = URLEncoder.encode(fullQuery, "UTF-8")
                    "https://www.google.com/search?q=$encoded"
                }
                SearchRoutingMode.INTERNAL_PUBLISHER_SEARCH -> {
                    val cleanKeyword = state.keywords.trim().ifBlank { "scientific research" }
                    val encoded = URLEncoder.encode(cleanKeyword, "UTF-8")
                    "${state.selectedPublisher.internalSearchUrl}$encoded"
                }
            }
        }

        /**
         * Rule-Based Parser generating real-time, human-readable English explanations.
         */
        fun generateExplanation(state: PublisherSearchUiState): Pair<List<String>, String> {
            val bullets = mutableListOf<String>()
            val cleanKeyword = state.keywords.trim().ifBlank { "scientific research" }

            // 1. Base keyword
            bullets.add("Searching for: $cleanKeyword")

            // 2. Exact match (quotes)
            if (state.isExactMatch) {
                bullets.add("Exact match required for: \"$cleanKeyword\"")
            }

            // 3. OR operator
            if (state.isOrActive && state.orTerm.trim().isNotBlank()) {
                bullets.add("Results must contain at least one of these terms.")
            }

            // 4. Site restriction
            bullets.add("Restricted exclusively to the domain: ${state.selectedPublisher.domain}")

            // 5. Filetype filter
            if (state.isFileTypeActive && state.fileType.trim().isNotBlank()) {
                val ext = state.fileType.trim().removePrefix(".").uppercase()
                bullets.add("Filtering for downloadable $ext documents only.")
            }

            // 6. Exclude operator (-)
            if (state.isExcludeActive && state.excludedTerm.trim().isNotBlank()) {
                val exWord = state.excludedTerm.trim().removePrefix("-")
                bullets.add("Excluding any results containing the word: $exWord")
            }

            // 7. Dynamic English Summary Paragraph
            val fileTypeDesc = if (state.isFileTypeActive && state.fileType.isNotBlank()) {
                "${state.fileType.trim().removePrefix(".").uppercase()} documents"
            } else {
                "documents"
            }
            val keywordsDesc = if (state.isOrActive && state.orTerm.trim().isNotBlank()) {
                "\"$cleanKeyword\" or \"${state.orTerm.trim()}\""
            } else {
                "\"$cleanKeyword\""
            }
            val excludeDesc = if (state.isExcludeActive && state.excludedTerm.trim().isNotBlank()) {
                ", while strictly excluding \"${state.excludedTerm.trim().removePrefix("-")}\""
            } else {
                ""
            }

            val summary = "In summary: This query commands Google to find $fileTypeDesc exclusively from ${state.selectedPublisher.shortName}, directly related to $keywordsDesc$excludeDesc."

            return Pair(bullets, summary)
        }

        /**
         * Backward-compatible alias for existing test suites.
         */
        fun generatePersianExplanation(state: PublisherSearchUiState): Pair<List<String>, String> =
            generateExplanation(state)
    }
}
