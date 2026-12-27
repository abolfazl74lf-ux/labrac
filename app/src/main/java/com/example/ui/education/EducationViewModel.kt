package com.example.ui.education

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * ViewModel powering the Education Video Tutorials Hub.
 */
class EducationViewModel(application: Application) : AndroidViewModel(application) {

    private val progressStore = EducationProgressStore.getInstance(application)

    val allVideos: List<EducationVideo> = EducationCatalog.videos

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedFilter = MutableStateFlow(EducationFilter.ALL)
    val selectedFilter: StateFlow<EducationFilter> = _selectedFilter.asStateFlow()

    val progressState: StateFlow<EducationProgressState> = progressStore.state

    val filteredVideos: StateFlow<List<EducationVideo>> = combine(
        _searchQuery,
        _selectedFilter,
        progressStore.state
    ) { query, filter, progress ->
        val normalizedQuery = query.trim().lowercase()
        allVideos.filter { video ->
            val matchesFilter = when (filter) {
                EducationFilter.ALL -> true
                EducationFilter.BOOKMARKED -> video.id in progress.bookmarkedVideoIds
                else -> video.category == filter.category
            }
            if (!matchesFilter) return@filter false
            if (normalizedQuery.isEmpty()) return@filter true
            video.title.lowercase().contains(normalizedQuery) ||
                video.description.lowercase().contains(normalizedQuery) ||
                video.category.label.lowercase().contains(normalizedQuery) ||
                video.level.lowercase().contains(normalizedQuery)
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = allVideos
    )

    fun onSearchQueryChange(newQuery: String) {
        _searchQuery.value = newQuery
    }

    fun onSelectFilter(filter: EducationFilter) {
        _selectedFilter.value = filter
    }

    fun toggleWatched(videoId: String) {
        viewModelScope.launch {
            progressStore.toggleWatched(videoId)
        }
    }

    fun markWatched(videoId: String) {
        viewModelScope.launch {
            progressStore.markWatched(videoId)
        }
    }

    fun toggleBookmarked(videoId: String) {
        viewModelScope.launch {
            progressStore.toggleBookmarked(videoId)
        }
    }
}
