package com.example.ui.references

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.example.data.db.DatabaseProvider
import com.example.data.references.CrossrefMetadataHelper
import com.example.data.references.FolderEntity
import com.example.data.references.PageSearchResult
import com.example.data.references.PaperEntity
import com.example.data.references.PaperIngestionWorker
import com.example.data.references.PdfProcessor
import com.example.data.references.ReferenceDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Data container representing a paper and all of its matched page-level snippets.
 */
data class PaperWithMatches(
    val paper: PaperEntity,
    val pageMatches: List<PageSearchResult>
)

/**
 * Aggregated live state of the [PaperIngestionWorker] unique work queue.
 */
data class BackgroundIngestionState(
    val isActive: Boolean = false,
    val isEnqueuedOnly: Boolean = false,
    val isStagingFiles: Boolean = false,
    val processedCount: Int = 0,
    val totalCount: Int = 0,
    val currentFileName: String = "",
    val failedCount: Int = 0,
    val succeededCount: Int = 0
)

/**
 * UI State and operations for the Mendeley-style Scientific Reference Center.
 * Handles folder organization, PDF import via SAF with metadata & text stripping,
 * and page-level full-text search using SQLite FTS4.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ReferenceViewModel @JvmOverloads constructor(
    application: Application,
    private val referenceDao: ReferenceDao = DatabaseProvider.getDatabase(application).referenceDao(),
    private val pdfProcessor: PdfProcessor = PdfProcessor(application)
) : AndroidViewModel(application) {

    init {
        seedSamplePapersIfEmpty()
    }

    private fun seedSamplePapersIfEmpty() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val existing = referenceDao.getAllPapers().firstOrNull() ?: emptyList()
                if (existing.isEmpty()) {
                    val demoPapers = listOf(
                        PaperEntity(
                            title = "Intelligent Hydrogels in Diagnostics and Therapeutics",
                            authors = "Anujit Ghosal",
                            journal = "Advanced Drug Delivery Reviews",
                            year = "2023",
                            doi = "10.1016/j.addr.2023.114820",
                            publisher = "Elsevier",
                            uri = "",
                            abstractText = "Stimuli-responsive smart hydrogels with biomimetic recognition properties for medical diagnosis and targeted therapy."
                        ),
                        PaperEntity(
                            title = "Total Synthesis of Marine Alkaloids via Catalytic Asymmetric Halocyclization",
                            authors = "A. Martinez, L. K. Chen, J. R. Thorne",
                            journal = "J. Am. Chem. Soc.",
                            year = "2024",
                            doi = "10.1021/jacs.3c14902",
                            publisher = "ACS",
                            uri = "",
                            abstractText = "Enantioselective total synthesis utilizing chiral phosphoramide-catalyzed halocyclization of polyene precursors."
                        ),
                        PaperEntity(
                            title = "Comprehensive 2D NMR Shift Assignments for Polyoxygenated Diterpenes",
                            authors = "S. H. Vance, T. B. Alverez, R. P. Tanaka",
                            journal = "Magn. Reson. Chem.",
                            year = "2023",
                            doi = "10.1002/mrc.5298",
                            publisher = "Wiley",
                            uri = "",
                            abstractText = "Complete 1H and 13C chemical shift assignments and NOESY correlations for secondary plant diterpenoids."
                        )
                    )
                    demoPapers.forEach { paper ->
                        referenceDao.insertPaper(paper)
                    }
                }
            }
        }
    }

    // --- Folder & Selection States ---
    val folders: StateFlow<List<FolderEntity>> = referenceDao.getAllFolders()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val _selectedFolderId = MutableStateFlow<Int?>(null)
    val selectedFolderId: StateFlow<Int?> = _selectedFolderId.asStateFlow()

    // --- Papers in Selected Folder (null = All Papers) ---
    val currentFolderPapers: StateFlow<List<PaperEntity>> = _selectedFolderId
        .flatMapLatest { folderId ->
            if (folderId == null) {
                referenceDao.getAllPapers()
            } else {
                referenceDao.getPapersByFolder(folderId)
            }
        }
        .catch { emit(emptyList()) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    // --- Search States & Page-Level FTS Results with Snippets ---
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    // Grouped by paper with list of page matches (ordered by page number)
    val searchResults: StateFlow<List<PaperWithMatches>> = combine(_searchQuery, _selectedFolderId) { query, folderId ->
        Pair(query, folderId)
    }
        .flatMapLatest { (query, folderId) ->
            val sanitized = sanitizeFtsQuery(query)
            if (sanitized.isBlank()) {
                flowOf(emptyList())
            } else {
                val flow = if (folderId == null) {
                    referenceDao.searchPagesWithSnippet(sanitized)
                } else {
                    referenceDao.searchPagesInFolderWithSnippet(folderId, sanitized)
                }
                flow.map { rawList ->
                    val grouped = rawList.groupBy { it.paper }
                    grouped.map { (paper, matches) ->
                        PaperWithMatches(
                            paper = paper,
                            pageMatches = matches.sortedBy { it.pageNumber }
                        )
                    }
                }.catch { e ->
                    Log.e("ReferenceViewModel", "Page FTS snippet search error: ${e.message}")
                    emit(emptyList())
                }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    // Map representation: Map<PaperEntity, List<PageSearchResult>>
    val searchResultsGrouped: StateFlow<Map<PaperEntity, List<PageSearchResult>>> = searchResults
        .map { list -> list.associate { it.paper to it.pageMatches } }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyMap()
        )

    // --- Background WorkManager PDF Ingestion State ---
    private val workManager: WorkManager by lazy {
        WorkManager.getInstance(application)
    }

    private val _isStagingFiles = MutableStateFlow(false)
    val isStagingFiles: StateFlow<Boolean> = _isStagingFiles.asStateFlow()

    val backgroundIngestionState: StateFlow<BackgroundIngestionState> = combine(
        workManager.getWorkInfosForUniqueWorkFlow(PaperIngestionWorker.UNIQUE_WORK_NAME)
            .catch { e ->
                Log.e("ReferenceViewModel", "WorkManager observation error: ${e.message}")
                emit(emptyList())
            },
        _isStagingFiles
    ) { workInfos, isStaging ->
        val activeInfos = workInfos.filter { info ->
            info.state == WorkInfo.State.ENQUEUED ||
                info.state == WorkInfo.State.RUNNING ||
                info.state == WorkInfo.State.BLOCKED
        }
        if (activeInfos.isEmpty()) {
            return@combine BackgroundIngestionState(
                isActive = false,
                isStagingFiles = isStaging,
                currentFileName = if (isStaging) "Preparing selected PDFs..." else ""
            )
        }

        var totalProcessed = 0
        var totalQueued = 0
        var totalFailed = 0
        var totalSucceeded = 0
        var runningFileName = ""
        var hasRunning = false

        activeInfos.forEach { info ->
            val progress = info.progress
            val taggedTotal = info.tags
                .firstOrNull { it.startsWith(PaperIngestionWorker.TAG_TOTAL_COUNT_PREFIX) }
                ?.removePrefix(PaperIngestionWorker.TAG_TOTAL_COUNT_PREFIX)
                ?.toIntOrNull() ?: 0
            val infoTotal = maxOf(
                progress.getInt(PaperIngestionWorker.KEY_TOTAL_COUNT, 0),
                taggedTotal
            )
            val infoProcessed = progress.getInt(PaperIngestionWorker.KEY_PROCESSED_COUNT, 0)
            val infoFailed = progress.getInt(PaperIngestionWorker.KEY_FAILED_COUNT, 0)
            val infoSucceeded = progress.getInt(PaperIngestionWorker.KEY_SUCCEEDED_COUNT, 0)

            totalQueued += infoTotal
            totalProcessed += infoProcessed
            totalFailed += infoFailed
            totalSucceeded += infoSucceeded

            if (info.state == WorkInfo.State.RUNNING) {
                hasRunning = true
                val candidateName = progress.getString(PaperIngestionWorker.KEY_CURRENT_FILE_NAME).orEmpty()
                if (candidateName.isNotBlank()) {
                    runningFileName = candidateName
                }
            }
        }

        BackgroundIngestionState(
            isActive = true,
            isEnqueuedOnly = !hasRunning,
            isStagingFiles = isStaging,
            processedCount = totalProcessed.coerceAtMost(totalQueued),
            totalCount = totalQueued,
            currentFileName = when {
                isStaging -> "Adding more PDFs to queue..."
                runningFileName.isNotBlank() -> runningFileName
                !hasRunning -> "Waiting to start background indexing..."
                else -> "Extracting text and metadata..."
            },
            failedCount = totalFailed,
            succeededCount = totalSucceeded
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = BackgroundIngestionState()
    )

    val isImporting: StateFlow<Boolean> = backgroundIngestionState
        .map { it.isActive || it.isStagingFiles }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = false
        )

    private val _isFetchingMetadata = MutableStateFlow(false)
    val isFetchingMetadata: StateFlow<Boolean> = _isFetchingMetadata.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    // =========================================================================
    // Folder Management
    // =========================================================================

    fun selectFolder(folderId: Int?) {
        _selectedFolderId.value = folderId
    }

    fun createFolder(name: String) {
        val trimmed = name.trim()
        if (trimmed.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                referenceDao.insertFolder(FolderEntity(name = trimmed))
            }.onFailure { e ->
                _statusMessage.value = "Failed to create folder: ${e.localizedMessage}"
            }
        }
    }

    fun deleteFolder(folderId: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                referenceDao.deleteFolderById(folderId)
                if (_selectedFolderId.value == folderId) {
                    _selectedFolderId.value = null
                }
            }.onFailure { e ->
                _statusMessage.value = "Failed to delete folder: ${e.localizedMessage}"
            }
        }
    }

    // =========================================================================
    // PDF Import & Page-Level Indexing
    // =========================================================================

    /**
     * Stages multiple selected PDF [uris] into internal storage immediately and enqueues
     * them onto the background [PaperIngestionWorker] unique work queue.
     */
    fun importPdfs(uris: List<Uri>, folderId: Int?) {
        if (uris.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            _isStagingFiles.value = true
            runCatching {
                PaperIngestionWorker.stageAndEnqueue(
                    context = getApplication(),
                    uris = uris,
                    folderId = folderId
                )
            }.onSuccess { result ->
                val msg = when {
                    result.queuedCount > 0 && result.failedToStageCount == 0 -> {
                        val noun = if (result.queuedCount == 1) "PDF" else "PDFs"
                        "Queued ${result.queuedCount} $noun for background indexing"
                    }
                    result.queuedCount > 0 && result.failedToStageCount > 0 -> {
                        "Queued ${result.queuedCount} PDF(s); ${result.failedToStageCount} could not be read"
                    }
                    else -> "Could not read selected PDF file(s)"
                }
                _statusMessage.value = msg
            }.onFailure { error ->
                _statusMessage.value = "Failed to queue PDFs: ${error.localizedMessage ?: "Unknown error"}"
            }
            _isStagingFiles.value = false
        }
    }

    /**
     * Single-URI convenience entry point delegating to the batch background worker queue.
     */
    fun importPdf(uri: Uri, folderId: Int?) {
        importPdfs(listOf(uri), folderId)
    }

    /**
     * Cancels all pending and currently running background PDF indexing batches.
     */
    fun cancelBackgroundIngestion() {
        workManager.cancelUniqueWork(PaperIngestionWorker.UNIQUE_WORK_NAME)
        _statusMessage.value = "Background indexing cancelled"
    }

    /**
     * Updates paper metadata (title, authors, journal, year, doi) in Room.
     */
    fun updatePaperMetadata(paperId: Int, title: String, authors: String, journal: String, year: String, doi: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val existing = referenceDao.getPaperById(paperId) ?: return@launch
            val updated = existing.copy(
                title = title.trim(),
                authors = authors.trim(),
                journal = journal.trim(),
                year = year.trim(),
                doi = doi.trim()
            )
            referenceDao.updatePaper(updated)
            _statusMessage.value = "Metadata updated successfully!"
        }
    }

    /**
     * Re-queries Crossref API for an existing paper using its DOI or a newly entered DOI.
     */
    fun fetchCrossrefForPaper(paperId: Int, targetDoi: String) {
        val clean = CrossrefMetadataHelper.cleanDoi(targetDoi)
        if (clean.isBlank()) {
            _statusMessage.value = "Invalid or blank DOI"
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            _isFetchingMetadata.value = true
            _statusMessage.value = "Querying Crossref for DOI: $clean..."
            val result = CrossrefMetadataHelper.fetchMetadataByDoi(clean)
            result.onSuccess { meta ->
                val existing = referenceDao.getPaperById(paperId) ?: return@onSuccess
                val updated = existing.copy(
                    title = meta.title.ifBlank { existing.title },
                    authors = meta.authors.ifBlank { existing.authors },
                    journal = meta.journal.ifBlank { existing.journal },
                    year = meta.year.ifBlank { existing.year },
                    doi = meta.doi,
                    abstractText = meta.abstractText.ifBlank { existing.abstractText },
                    keywords = meta.keywords.ifBlank { existing.keywords },
                    volume = meta.volume.ifBlank { existing.volume },
                    issue = meta.issue.ifBlank { existing.issue },
                    pagesRange = meta.pagesRange.ifBlank { existing.pagesRange },
                    publisher = meta.publisher.ifBlank { existing.publisher }
                )
                referenceDao.updatePaper(updated)
                _statusMessage.value = "Enriched from Crossref: \"${meta.title.take(35)}...\""
            }.onFailure { e ->
                _statusMessage.value = "Crossref lookup failed: ${e.message}"
            }
            _isFetchingMetadata.value = false
        }
    }

    // =========================================================================
    // Full-Text Search
    // =========================================================================

    /**
     * Triggers page-level full-text keyword search across all indexed PDFs.
     */
    fun searchPapers(query: String) {
        _searchQuery.value = query
    }

    fun clearSearch() {
        _searchQuery.value = ""
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    // =========================================================================
    // Paper Actions
    // =========================================================================

    fun deletePaper(paperId: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                referenceDao.deletePaperWithPages(paperId)
            }.onFailure { e ->
                _statusMessage.value = "Failed to delete paper: ${e.localizedMessage}"
            }
        }
    }

    fun movePaperToFolder(paperId: Int, newFolderId: Int?) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                referenceDao.updatePaperFolder(paperId, newFolderId)
            }.onFailure { e ->
                _statusMessage.value = "Failed to move paper: ${e.localizedMessage}"
            }
        }
    }

    // =========================================================================
    // Private Helpers
    // =========================================================================

    /**
     * Sanitizes user input into a safe FTS4 query with prefix wildcard support.
     * Strips SQLite FTS syntax operators and punctuation (including hyphens and slashes)
     * so chemical names, abbreviations, and DOIs (e.g., ATR-FTIR, 10.1021/acs) search cleanly without syntax errors.
     */
    private fun sanitizeFtsQuery(raw: String): String {
        val cleaned = raw.replace(Regex("[*\"\'^~:()\\-/,.;?!\\[\\]{}]"), " ").trim()
        if (cleaned.isBlank()) return ""
        val terms = cleaned.split("\\s+".toRegex()).filter { it.isNotBlank() }
        if (terms.isEmpty()) return ""
        return terms.joinToString(" ") { "$it*" }
    }

    companion object {
        fun Factory(application: Application): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                    return ReferenceViewModel(application) as T
                }
            }
    }
}
