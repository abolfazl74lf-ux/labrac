package com.example.data.references

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.data.db.DatabaseProvider
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.coroutines.coroutineContext

/**
 * Serializable entry stored in a batch manifest JSON file so arbitrarily large
 * PDF selections never hit WorkManager's 10 KB Data payload limit.
 */
data class StagedPaperItem(
    val localPath: String,
    val displayName: String,
    val folderId: Int? = null
)

/**
 * Result returned after staging SAF URIs into app-private storage and enqueueing background work.
 */
data class BatchEnqueueResult(
    val queuedCount: Int,
    val failedToStageCount: Int
)

/**
 * Background [CoroutineWorker] that processes staged scientific PDF batches sequentially:
 * - Runs as a foreground worker (`dataSync`) so Android does not throttle long indexing jobs.
 * - Extracts page-level full text + Crossref/fallback metadata one PDF at a time to prevent OOM.
 * - Saves each paper immediately to Room FTS4 so completed papers appear and are searchable live.
 * - Emits live progress via [setProgress] and updates ongoing/completion notifications safely.
 */
class PaperIngestionWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    private val referenceDao: ReferenceDao by lazy {
        DatabaseProvider.getDatabase(applicationContext).referenceDao()
    }
    private val pdfProcessor: PdfProcessor by lazy {
        PdfProcessor(applicationContext)
    }
    private val notificationManager: NotificationManager by lazy {
        applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        ensureNotificationChannel()

        val manifestPath = inputData.getString(KEY_MANIFEST_PATH).orEmpty()
        val manifestFile = File(manifestPath)
        if (manifestPath.isBlank() || !manifestFile.exists()) {
            Log.w(TAG, "Batch manifest missing: $manifestPath")
            return@withContext Result.failure(
                workDataOf(KEY_FAILED_COUNT to 1, KEY_PROCESSED_COUNT to 0, KEY_TOTAL_COUNT to 0)
            )
        }

        val items: List<StagedPaperItem> = try {
            val json = manifestFile.readText()
            val listType = object : TypeToken<List<StagedPaperItem>>() {}.type
            Gson().fromJson<List<StagedPaperItem>>(json, listType).orEmpty()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to read batch manifest: ${e.message}")
            manifestFile.delete()
            return@withContext Result.failure(
                workDataOf(KEY_FAILED_COUNT to 1, KEY_PROCESSED_COUNT to 0, KEY_TOTAL_COUNT to 0)
            )
        }

        if (items.isEmpty()) {
            manifestFile.delete()
            return@withContext Result.success(
                workDataOf(KEY_PROCESSED_COUNT to 0, KEY_TOTAL_COUNT to 0, KEY_SUCCEEDED_COUNT to 0, KEY_FAILED_COUNT to 0)
            )
        }

        try {
            PDFBoxResourceLoader.init(applicationContext)
        } catch (t: Throwable) {
            Log.w(TAG, "PDFBox init warning inside worker: ${t.message}")
        }

        val totalCount = items.size
        var succeededCount = 0
        var failedCount = 0
        var nextIndexToProcess = 0
        val insertedPaths = mutableSetOf<String>()

        try {
            trySetForeground(processed = 0, total = totalCount, currentFileName = items.first().displayName)

            for ((index, item) in items.withIndex()) {
                coroutineContext.ensureActive()
                if (isStopped) {
                    throw CancellationException("Worker stopped")
                }

                nextIndexToProcess = index
                val currentDisplay = item.displayName.ifBlank { File(item.localPath).name }

                // Emit live progress before starting current file
                setProgress(
                    workDataOf(
                        KEY_PROCESSED_COUNT to index,
                        KEY_TOTAL_COUNT to totalCount,
                        KEY_SUCCEEDED_COUNT to succeededCount,
                        KEY_FAILED_COUNT to failedCount,
                        KEY_CURRENT_FILE_NAME to currentDisplay
                    )
                )
                updateProgressNotification(
                    processed = index,
                    total = totalCount,
                    currentFileName = currentDisplay
                )

                val stagedFile = File(item.localPath)
                try {
                    val processResult = pdfProcessor.processPdfFile(stagedFile, currentDisplay).getOrThrow()

                    coroutineContext.ensureActive()

                    val paper = PaperEntity(
                        folderId = item.folderId,
                        title = processResult.title,
                        authors = processResult.author,
                        journal = processResult.journal,
                        year = processResult.year,
                        uri = stagedFile.absolutePath,
                        addedDate = System.currentTimeMillis(),
                        doi = processResult.doi,
                        fileSize = processResult.fileSize,
                        abstractText = processResult.abstractText,
                        keywords = processResult.keywords,
                        volume = processResult.volume,
                        issue = processResult.issue,
                        pagesRange = processResult.pagesRange,
                        publisher = processResult.publisher
                    )

                    // Page 0: Comprehensive metadata, overview & abstract index for instant FTS4 matching
                    val pagesWithMetadata = mutableListOf<ExtractedPdfPage>()
                    val metaOverview = buildString {
                        append("Title: ").append(processResult.title).append("\n")
                        append("Authors: ").append(processResult.author).append("\n")
                        if (processResult.journal.isNotBlank()) append("Journal: ").append(processResult.journal).append(" ")
                        if (processResult.volume.isNotBlank()) append("Vol. ").append(processResult.volume).append(" ")
                        if (processResult.issue.isNotBlank()) append("No. ").append(processResult.issue).append(" ")
                        if (processResult.pagesRange.isNotBlank()) append("pp. ").append(processResult.pagesRange).append("\n")
                        if (processResult.year.isNotBlank()) append("Year: ").append(processResult.year).append("\n")
                        if (processResult.doi.isNotBlank()) append("DOI: ").append(processResult.doi).append("\n")
                        if (processResult.publisher.isNotBlank()) append("Publisher: ").append(processResult.publisher).append("\n")
                        if (processResult.keywords.isNotBlank()) append("Keywords: ").append(processResult.keywords).append("\n")
                        if (processResult.abstractText.isNotBlank()) append("Abstract: ").append(processResult.abstractText).append("\n")
                    }
                    pagesWithMetadata.add(ExtractedPdfPage(pageNumber = 0, text = metaOverview.trim()))
                    pagesWithMetadata.addAll(processResult.pages)

                    // Save paper and FTS index immediately so it appears live in Reference Center
                    referenceDao.insertPaperWithPages(paper = paper, pages = pagesWithMetadata)
                    insertedPaths.add(stagedFile.absolutePath)
                    succeededCount++
                    nextIndexToProcess = index + 1
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    Log.w(TAG, "Skipping unreadable PDF '$currentDisplay': ${t.message}")
                    failedCount++
                    nextIndexToProcess = index + 1
                    // Remove broken/encrypted staged file so it doesn't accumulate on disk
                    runCatching {
                        if (stagedFile.exists() && stagedFile.absolutePath !in insertedPaths) {
                            stagedFile.delete()
                        }
                    }
                }

                // Emit updated completed count after each file finishes
                setProgress(
                    workDataOf(
                        KEY_PROCESSED_COUNT to (index + 1),
                        KEY_TOTAL_COUNT to totalCount,
                        KEY_SUCCEEDED_COUNT to succeededCount,
                        KEY_FAILED_COUNT to failedCount,
                        KEY_CURRENT_FILE_NAME to currentDisplay
                    )
                )
            }

            postCompletionNotification(succeededCount = succeededCount, failedCount = failedCount)

            Result.success(
                workDataOf(
                    KEY_PROCESSED_COUNT to totalCount,
                    KEY_TOTAL_COUNT to totalCount,
                    KEY_SUCCEEDED_COUNT to succeededCount,
                    KEY_FAILED_COUNT to failedCount
                )
            )
        } catch (ce: CancellationException) {
            // Clean up any unprocessed staged PDFs when the user cancels mid-batch
            for (i in nextIndexToProcess until items.size) {
                val path = items[i].localPath
                if (path !in insertedPaths) {
                    runCatching { File(path).delete() }
                }
            }
            if (succeededCount > 0) {
                postCancelledNotification(succeededCount = succeededCount, remainingCount = totalCount - succeededCount - failedCount)
            } else {
                cancelProgressNotification()
            }
            throw ce
        } finally {
            runCatching {
                if (manifestFile.exists()) {
                    manifestFile.delete()
                }
            }
        }
    }

    override suspend fun getForegroundInfo(): ForegroundInfo {
        ensureNotificationChannel()
        val total = inputData.getInt(KEY_TOTAL_COUNT, 1).coerceAtLeast(1)
        return createForegroundInfo(processed = 0, total = total, currentFileName = "Preparing PDFs...")
    }

    private suspend fun trySetForeground(processed: Int, total: Int, currentFileName: String) {
        try {
            setForeground(createForegroundInfo(processed, total, currentFileName))
        } catch (e: Exception) {
            // On Android 12+ background FGS restrictions or denied notification permission,
            // fall back gracefully so indexing still runs safely inside WorkManager.
            Log.w(TAG, "Unable to promote worker to foreground service: ${e.message}")
        }
    }

    private fun createForegroundInfo(
        processed: Int,
        total: Int,
        currentFileName: String
    ): ForegroundInfo {
        val notification = buildProgressNotification(processed, total, currentFileName)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                PROGRESS_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            ForegroundInfo(PROGRESS_NOTIFICATION_ID, notification)
        }
    }

    private fun buildProgressNotification(
        processed: Int,
        total: Int,
        currentFileName: String
    ) = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
        .setSmallIcon(android.R.drawable.stat_notify_sync)
        .setContentTitle(
            if (total > 1) {
                "Indexing Papers (${(processed + 1).coerceAtMost(total)} of $total)"
            } else {
                "Indexing Paper"
            }
        )
        .setContentText(currentFileName)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setSilent(true)
        .setPriority(NotificationCompat.PRIORITY_LOW)
        .setCategory(NotificationCompat.CATEGORY_PROGRESS)
        .setProgress(total.coerceAtLeast(1), processed.coerceIn(0, total.coerceAtLeast(1)), false)
        .setContentIntent(buildLaunchAppPendingIntent())
        .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        .addAction(
            android.R.drawable.ic_menu_close_clear_cancel,
            "Cancel",
            WorkManager.getInstance(applicationContext).createCancelPendingIntent(id)
        )
        .build()

    private fun updateProgressNotification(processed: Int, total: Int, currentFileName: String) {
        if (!canPostNotifications()) return
        runCatching {
            NotificationManagerCompat.from(applicationContext).notify(
                PROGRESS_NOTIFICATION_ID,
                buildProgressNotification(processed, total, currentFileName)
            )
        }
    }

    private fun cancelProgressNotification() {
        runCatching {
            NotificationManagerCompat.from(applicationContext).cancel(PROGRESS_NOTIFICATION_ID)
        }
    }

    private fun postCompletionNotification(succeededCount: Int, failedCount: Int) {
        cancelProgressNotification()
        if (!canPostNotifications()) return

        val (title, message) = when {
            succeededCount > 0 && failedCount == 0 -> {
                val noun = if (succeededCount == 1) "paper" else "papers"
                "Indexing Complete" to "$succeededCount $noun added and indexed for full-text search"
            }
            succeededCount > 0 && failedCount > 0 -> {
                val noun = if (succeededCount == 1) "paper" else "papers"
                val failNoun = if (failedCount == 1) "file" else "files"
                "Indexing Complete (Partial)" to "$succeededCount $noun indexed, $failedCount $failNoun skipped"
            }
            else -> {
                val failNoun = if (failedCount == 1) "PDF" else "PDFs"
                "Indexing Failed" to "Could not index $failedCount selected $failNoun"
            }
        }

        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(
                if (succeededCount > 0) android.R.drawable.stat_sys_download_done
                else android.R.drawable.stat_notify_error
            )
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setAutoCancel(true)
            .setOngoing(false)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(buildLaunchAppPendingIntent())
            .build()

        runCatching {
            NotificationManagerCompat.from(applicationContext).notify(SUMMARY_NOTIFICATION_ID, notification)
        }
    }

    private fun postCancelledNotification(succeededCount: Int, remainingCount: Int) {
        cancelProgressNotification()
        if (!canPostNotifications()) return
        val noun = if (succeededCount == 1) "paper" else "papers"
        val message = "$succeededCount $noun saved before cancellation" +
            if (remainingCount > 0) " ($remainingCount remaining skipped)." else "."
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("Indexing Cancelled")
            .setContentText(message)
            .setAutoCancel(true)
            .setOngoing(false)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(buildLaunchAppPendingIntent())
            .build()
        runCatching {
            NotificationManagerCompat.from(applicationContext).notify(SUMMARY_NOTIFICATION_ID, notification)
        }
    }

    private fun canPostNotifications(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun buildLaunchAppPendingIntent(): PendingIntent? {
        val launchIntent = applicationContext.packageManager
            .getLaunchIntentForPackage(applicationContext.packageName)
            ?.apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            } ?: return null
        return PendingIntent.getActivity(
            applicationContext,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val existing = notificationManager.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Reference PDF Indexing",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Shows progress while scientific PDFs are indexed in the background"
                    setShowBadge(false)
                }
                notificationManager.createNotificationChannel(channel)
            }
        }
    }

    companion object {
        private const val TAG = "PaperIngestionWorker"

        const val UNIQUE_WORK_NAME = "reference_center_pdf_ingestion"
        const val TAG_PDF_INGESTION = "reference_pdf_ingestion_tag"
        const val TAG_TOTAL_COUNT_PREFIX = "total_count:"
        const val CHANNEL_ID = "reference_pdf_indexing_channel"
        const val PROGRESS_NOTIFICATION_ID = 4101
        const val SUMMARY_NOTIFICATION_ID = 4102

        const val KEY_MANIFEST_PATH = "manifest_path"
        const val KEY_PROCESSED_COUNT = "processed_count"
        const val KEY_TOTAL_COUNT = "total_count"
        const val KEY_SUCCEEDED_COUNT = "succeeded_count"
        const val KEY_FAILED_COUNT = "failed_count"
        const val KEY_CURRENT_FILE_NAME = "current_file_name"

        private const val PAPERS_DIR = "scientific_papers"
        private const val QUEUE_DIR = "scientific_papers_queue"

        /**
         * Immediately copies all selected SAF [uris] into app-private internal storage
         * (preventing [SecurityException] after leaving the app) and enqueues a background
         * [PaperIngestionWorker] batch onto the unique work queue.
         */
        suspend fun stageAndEnqueue(
            context: Context,
            uris: List<Uri>,
            folderId: Int?
        ): BatchEnqueueResult = withContext(Dispatchers.IO) {
            if (uris.isEmpty()) return@withContext BatchEnqueueResult(0, 0)

            val appContext = context.applicationContext
            val papersDir = File(appContext.filesDir, PAPERS_DIR).apply { mkdirs() }
            val queueDir = File(appContext.filesDir, QUEUE_DIR).apply { mkdirs() }
            val resolver = appContext.contentResolver

            val stagedItems = mutableListOf<StagedPaperItem>()
            var failedToStage = 0

            uris.forEachIndexed { index, uri ->
                // Best-effort persistable grant before copying
                runCatching {
                    resolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }

                val displayName = resolveDisplayName(appContext, uri)
                    ?: "paper_${index + 1}.pdf"
                val sanitizedName = displayName
                    .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                    .let { if (it.endsWith(".pdf", ignoreCase = true)) it else "$it.pdf" }
                val targetFile = File(
                    papersDir,
                    "${System.currentTimeMillis()}_${index}_${sanitizedName}"
                )

                val copied = try {
                    resolver.openInputStream(uri)?.use { input ->
                        targetFile.outputStream().use { output ->
                            input.copyTo(output)
                        }
                    } != null && targetFile.exists() && targetFile.length() > 0L
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to stage URI $uri: ${e.message}")
                    false
                }

                if (copied) {
                    stagedItems.add(
                        StagedPaperItem(
                            localPath = targetFile.absolutePath,
                            displayName = displayName,
                            folderId = folderId
                        )
                    )
                } else {
                    failedToStage++
                    runCatching { if (targetFile.exists()) targetFile.delete() }
                }
            }

            if (stagedItems.isEmpty()) {
                return@withContext BatchEnqueueResult(queuedCount = 0, failedToStageCount = failedToStage)
            }

            val manifestFile = File(queueDir, "batch_${UUID.randomUUID()}.json")
            manifestFile.writeText(Gson().toJson(stagedItems))

            val request = OneTimeWorkRequestBuilder<PaperIngestionWorker>()
                .setInputData(
                    workDataOf(
                        KEY_MANIFEST_PATH to manifestFile.absolutePath,
                        KEY_TOTAL_COUNT to stagedItems.size
                    )
                )
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .addTag(TAG_PDF_INGESTION)
                .addTag("$TAG_TOTAL_COUNT_PREFIX${stagedItems.size}")
                .build()

            WorkManager.getInstance(appContext).enqueueUniqueWork(
                UNIQUE_WORK_NAME,
                ExistingWorkPolicy.APPEND_OR_REPLACE,
                request
            )

            BatchEnqueueResult(
                queuedCount = stagedItems.size,
                failedToStageCount = failedToStage
            )
        }

        private fun resolveDisplayName(context: Context, uri: Uri): String? {
            return try {
                context.contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx != -1) cursor.getString(idx) else null
                    } else null
                }
            } catch (_: Exception) {
                null
            }
        }
    }
}
