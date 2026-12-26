package com.example.ui.safety.sds

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.log10
import kotlin.math.pow

data class SdsFile(
    val name: String,
    val displayTitle: String,
    val casNumber: String? = null,
    val signalWord: String? = null,
    val originalFileName: String = name,
    val file: File,
    val sizeFormatted: String,
    val isMetadataParsed: Boolean = false
)

data class SdsImportProgress(
    val processedCount: Int,
    val totalCount: Int,
    val currentFileName: String
)

data class SdsUiState(
    val isOnlineSearchMode: Boolean = true,
    val query: String = "",
    val offlineFilterQuery: String = "",
    val savedFiles: List<SdsFile> = emptyList(),
    val importProgress: SdsImportProgress? = null,
    val isUpgradingMetadata: Boolean = false
) {
    val isImporting: Boolean
        get() = importProgress != null
}

class OfflineSdsViewModel(application: Application) : AndroidViewModel(application) {
    private val _uiState = MutableStateFlow(SdsUiState())
    val uiState: StateFlow<SdsUiState> = _uiState.asStateFlow()

    private val sdsDir = File(application.filesDir, "sds_pdfs")
    private val metadataStore = SdsMetadataStore(application)
    private val metadataExtractor by lazy { SdsPdfMetadataExtractor(application) }
    private var upgradeJob: Job? = null

    init {
        if (!sdsDir.exists()) {
            sdsDir.mkdirs()
        }
        loadSavedFiles()
    }

    fun setOnlineSearchMode(isOnline: Boolean) {
        _uiState.update { it.copy(isOnlineSearchMode = isOnline) }
        if (!isOnline) {
            upgradeUnparsedSavedFilesIfNeeded()
        }
    }

    fun onQueryChanged(query: String) {
        _uiState.update { it.copy(query = query) }
    }

    fun onOfflineFilterQueryChanged(filterQuery: String) {
        _uiState.update { it.copy(offlineFilterQuery = filterQuery) }
    }

    fun loadSavedFiles() {
        viewModelScope.launch(Dispatchers.IO) {
            refreshSavedFilesSync()
        }
    }

    private fun refreshSavedFilesSync() {
        val metadataByFile = metadataStore.getAll()
        val files = sdsDir.listFiles()
            ?.filter { it.isFile && it.extension.equals("pdf", ignoreCase = true) }
            ?.map { file ->
                val stored = metadataByFile[file.name]
                val displayTitle = stored?.displayTitle?.takeIf { it.isNotBlank() }
                    ?: FileNameUtils.sanitizeFallbackTitle(file.name)
                SdsFile(
                    name = file.name,
                    displayTitle = displayTitle,
                    casNumber = stored?.casNumber,
                    signalWord = stored?.signalWord,
                    originalFileName = stored?.originalFileName ?: file.name,
                    file = file,
                    sizeFormatted = formatFileSize(file.length()),
                    isMetadataParsed = stored?.isParsed == true
                )
            }
            ?.sortedBy { it.displayTitle.lowercase(Locale.ROOT) }
            ?: emptyList()

        _uiState.update { it.copy(savedFiles = files) }
    }

    fun importPdf(uri: Uri) {
        importPdfs(listOf(uri))
    }

    fun importPdfs(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val context = getApplication<Application>()
            val contentResolver = context.contentResolver
            val stagedEntries = mutableListOf<Pair<File, String>>()

            // Stage every selected URI immediately into private cache so background parsing
            // never fails if temporary SAF read permissions expire mid-batch.
            uris.forEachIndexed { index, uri ->
                val originalFileName = resolveDisplayName(uri)
                    ?: "imported_sds_${System.currentTimeMillis()}_$index.pdf"
                val tempFile = File(
                    context.cacheDir,
                    "sds_stage_${System.currentTimeMillis()}_${index}.pdf"
                )
                try {
                    contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(tempFile).use { output ->
                            input.copyTo(output)
                        }
                    }
                    if (tempFile.exists() && tempFile.length() > 0L) {
                        stagedEntries += tempFile to originalFileName
                    } else {
                        tempFile.delete()
                    }
                } catch (e: Exception) {
                    tempFile.delete()
                    e.printStackTrace()
                }
            }

            if (stagedEntries.isEmpty()) {
                _uiState.update { it.copy(importProgress = null) }
                return@launch
            }

            try {
                val total = stagedEntries.size
                stagedEntries.forEachIndexed { index, (stagedFile, originalFileName) ->
                    _uiState.update {
                        it.copy(
                            importProgress = SdsImportProgress(
                                processedCount = index,
                                totalCount = total,
                                currentFileName = FileNameUtils.sanitizeFallbackTitle(originalFileName)
                            )
                        )
                    }

                    try {
                        val extracted = metadataExtractor.extract(stagedFile, originalFileName)
                        val destFileName = FileNameUtils.generateFileNameFromTitle(
                            title = extracted.chemicalName,
                            directory = sdsDir
                        )
                        val destinationFile = File(sdsDir, destFileName)
                        stagedFile.copyTo(destinationFile, overwrite = false)

                        metadataStore.put(
                            SdsStoredMetadata(
                                fileName = destFileName,
                                displayTitle = extracted.chemicalName,
                                casNumber = extracted.casNumber,
                                signalWord = extracted.signalWord,
                                originalFileName = originalFileName,
                                isParsed = true,
                                isManuallyRenamed = false
                            )
                        )
                        refreshSavedFilesSync()
                    } catch (e: Exception) {
                        e.printStackTrace()
                    } finally {
                        if (stagedFile.exists()) {
                            stagedFile.delete()
                        }
                    }
                }
            } finally {
                stagedEntries.forEach { (stagedFile, _) ->
                    if (stagedFile.exists()) stagedFile.delete()
                }
                _uiState.update { it.copy(importProgress = null) }
            }
        }
    }

    fun upgradeUnparsedSavedFilesIfNeeded() {
        if (upgradeJob?.isActive == true) return
        upgradeJob = viewModelScope.launch(Dispatchers.IO) {
            val existingFiles = sdsDir.listFiles()
                ?.filter { it.isFile && it.extension.equals("pdf", ignoreCase = true) }
                ?: return@launch

            val metadataByFile = metadataStore.getAll()
            val filesToUpgrade = existingFiles.filter { file ->
                val stored = metadataByFile[file.name]
                stored == null || (!stored.isParsed && !stored.isManuallyRenamed)
            }

            if (filesToUpgrade.isEmpty()) return@launch

            _uiState.update { it.copy(isUpgradingMetadata = true) }
            try {
                filesToUpgrade.forEach { file ->
                    val existing = metadataByFile[file.name]
                    val extracted = metadataExtractor.extract(file, existing?.originalFileName ?: file.name)
                    metadataStore.put(
                        SdsStoredMetadata(
                            fileName = file.name,
                            displayTitle = extracted.chemicalName,
                            casNumber = extracted.casNumber,
                            signalWord = extracted.signalWord,
                            originalFileName = existing?.originalFileName ?: file.name,
                            isParsed = true,
                            isManuallyRenamed = false
                        )
                    )
                    refreshSavedFilesSync()
                }
            } finally {
                _uiState.update { it.copy(isUpgradingMetadata = false) }
            }
        }
    }

    fun renamePdf(sdsFile: SdsFile, newDisplayTitle: String): Boolean {
        val cleanTitle = FileNameUtils.stripPdfExtension(newDisplayTitle).trim()
        if (cleanTitle.isBlank()) return false

        val sanitizedFileName = FileNameUtils.sanitizeRename(cleanTitle)
        val targetFile = File(sdsDir, sanitizedFileName)

        if (targetFile.exists() && targetFile.absolutePath != sdsFile.file.absolutePath) {
            return false
        }

        val renamedOnDisk = if (targetFile.absolutePath == sdsFile.file.absolutePath) {
            true
        } else {
            sdsFile.file.renameTo(targetFile)
        }

        if (renamedOnDisk) {
            metadataStore.rename(
                oldFileName = sdsFile.name,
                newFileName = targetFile.name,
                newDisplayTitle = cleanTitle,
                fallbackCas = sdsFile.casNumber,
                fallbackSignalWord = sdsFile.signalWord,
                fallbackOriginalFileName = sdsFile.originalFileName
            )
            loadSavedFiles()
        }
        return renamedOnDisk
    }

    fun deletePdf(file: File) {
        viewModelScope.launch(Dispatchers.IO) {
            if (file.exists()) {
                file.delete()
            }
            metadataStore.remove(file.name)
            refreshSavedFilesSync()
        }
    }

    private fun resolveDisplayName(uri: Uri): String? {
        val contentResolver = getApplication<Application>().contentResolver
        return try {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (nameIndex != -1) cursor.getString(nameIndex) else null
                    } else {
                        null
                    }
                }
        } catch (_: Exception) {
            null
        }
    }

    private fun formatFileSize(sizeInBytes: Long): String {
        if (sizeInBytes <= 0) return "0 B"
        val units = arrayOf("B", "KB", "MB", "GB", "TB")
        val digitGroups = (log10(sizeInBytes.toDouble()) / log10(1024.0)).toInt()
            .coerceIn(0, units.lastIndex)
        return String.format(
            Locale.US,
            "%.1f %s",
            sizeInBytes / 1024.0.pow(digitGroups.toDouble()),
            units[digitGroups]
        )
    }
}
