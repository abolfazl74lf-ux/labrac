package com.example.data

/**
 * Shared reactive load state for offline gzipped spectral reference databases
 * (`assets/ftir_library.json.gz`, `assets/raman_library.json.gz`).
 */
data class DbLoadState(
    val isLoading: Boolean = true,
    val loadedCount: Int = 0,
    val sourceLabel: String = "Loading offline library...",
    val diagnosticMessage: String? = null
)
