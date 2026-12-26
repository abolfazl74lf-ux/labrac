package com.example.data.references

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Result data class containing extracted PDF metadata and its page-by-page content.
 */
data class PdfProcessResult(
    val title: String,
    val author: String,
    val creationDate: String,
    val year: String,
    val pages: List<ExtractedPdfPage>,
    val pageCount: Int,
    val originalFileName: String,
    val journal: String = "",
    val doi: String = "",
    val fileSize: String = "",
    val abstractText: String = "",
    val keywords: String = "",
    val volume: String = "",
    val issue: String = "",
    val pagesRange: String = "",
    val publisher: String = ""
)

/**
 * Robust utility for reading PDF files selected via Storage Access Framework (SAF).
 * Delegates to [PdfMetadataExtractor] for Mendeley-style DOI detection, CrossRef API integration,
 * and page-level FTS text stripping.
 */
class PdfProcessor(private val context: Context) {

    private val extractor = PdfMetadataExtractor(context)

    /**
     * Processes a PDF file from a given content [Uri] obtained via SAF.
     */
    suspend fun processPdf(uri: Uri): Result<PdfProcessResult> = withContext(Dispatchers.IO) {
        extractor.extract(uri).map { meta ->
            meta.toProcessResult("paper_${System.currentTimeMillis()}.pdf")
        }
    }

    /**
     * Processes a PDF file already staged inside internal app storage.
     */
    suspend fun processPdfFile(
        file: File,
        displayName: String
    ): Result<PdfProcessResult> = withContext(Dispatchers.IO) {
        extractor.extractFromFile(file, displayName).map { meta ->
            meta.toProcessResult(displayName)
        }
    }

    private fun ExtractedReferenceMetadata.toProcessResult(fileName: String) = PdfProcessResult(
        title = title,
        author = authors,
        creationDate = "",
        year = year,
        pages = pages,
        pageCount = pageCount,
        originalFileName = fileName,
        journal = journal,
        doi = doi,
        fileSize = fileSize,
        abstractText = abstractText,
        keywords = keywords,
        volume = volume,
        issue = issue,
        pagesRange = pagesRange,
        publisher = publisher
    )
}
