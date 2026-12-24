/*
 * Copyright (C) 2026 CNFSD Labs
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package app.honmani.reader.data.ocr

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ForegroundInfo
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import app.honmani.reader.AppContainer
import app.honmani.reader.HonmaniApplication
import app.honmani.reader.R
import app.honmani.reader.data.library.BookImporter
import app.honmani.reader.data.library.BookSource
import app.honmani.reader.sharedui.ocr.pdfOcrFailureText
import java.io.File
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.roundToInt
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Resumable foreground worker that converts a Japanese scanned PDF into a reflowable EPUB 3 using
 * NDLOCR-Lite v2 (`container.pdfOcrPipeline`) with per-page checkpoints under
 * `<noBackupFilesDir>/pdf-ocr-jobs/<jobId>/`.
 *
 * On completion, imports the generated EPUB via [BookImporter.importGeneratedEpub] preserving the
 * source PDF SHA-256 hash so re-importing the same PDF deduplicates without re-OCRing, then cleans
 * up the temporary job directory. On cancellation or failure, checkpoints remain on disk so a
 * subsequent run resumes at the next uncompleted page.
 */
class PdfOcrWorker(
    context: Context,
    parameters: WorkerParameters,
) : CoroutineWorker(context, parameters) {

    override suspend fun doWork(): Result {
        val jobId = inputData.getString(KEY_JOB_ID)?.takeIf { it.isNotBlank() } ?: return Result.failure()
        val pdfPath = inputData.getString(KEY_PDF_PATH)?.takeIf { it.isNotBlank() } ?: return Result.failure()
        val title = inputData.getString(KEY_TITLE)?.takeIf { it.isNotBlank() } ?: "PDF"
        val sourceHash = inputData.getString(KEY_SOURCE_HASH)?.takeIf { it.isNotBlank() } ?: return Result.failure()
        val pageCount = inputData.getInt(KEY_PAGE_COUNT, 0)

        val pdfFile = File(pdfPath)
        if (!pdfFile.isFile) {
            return failureData(jobId, title, applicationContext.getString(R.string.pdf_ocr_source_missing))
        }

        val container = (applicationContext as HonmaniApplication).container
        val workDir = jobWorkDir(applicationContext, jobId)
        val outputEpub = File(workDir, OUTPUT_EPUB_NAME)
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        val notificationId = notificationIdFor(jobId)

        try {
            runInForeground(
                notificationId = notificationId,
                title = title,
                text = applicationContext.getString(R.string.pdf_ocr_preparing),
                progressMax = 0,
                progressCurrent = 0,
            )
            // One after the other: the models of two conversions at once are too much for many phones.
            return oneAtATime.withLock {
                convert(container, jobId, title, sourceHash, pageCount, pdfFile, workDir, outputEpub, manager, notificationId)
            }
        } finally {
            manager.cancel(notificationId)
        }
    }

    @SuppressLint("NewApi")
    private suspend fun convert(
        container: AppContainer,
        jobId: String,
        title: String,
        sourceHash: String,
        pageCount: Int,
        pdfFile: File,
        workDir: File,
        outputEpub: File,
        manager: NotificationManager,
        notificationId: Int,
    ): Result {
        var lastPostedMs = 0L
        var lastPercent = -1
        val guard = JobCrashGuard.of(applicationContext, "pdf")

        try {
            // Tells the library that this one is no longer waiting.
            setProgress(workDataOf(KEY_JOB_ID to jobId, KEY_TITLE to title, KEY_PHASE to PHASE_RUNNING, KEY_TOTAL_PAGES to pageCount))

            // Download NDLOCR-Lite models first if not installed yet.
            if (!container.ocrModelStore.checkInstalled()) {
                container.ocrModelStore.downloadAll { dl ->
                    val pct = (dl.fraction * 100f).roundToInt().coerceIn(0, 100)
                    val now = System.currentTimeMillis()
                    if (pct != lastPercent && (now - lastPostedMs >= POST_INTERVAL_MS || pct == 100)) {
                        lastPostedMs = now
                        lastPercent = pct
                        setProgress(
                            workDataOf(
                                KEY_JOB_ID to jobId,
                                KEY_TITLE to title,
                                KEY_PHASE to PHASE_DOWNLOADING,
                                KEY_MODEL_INDEX to dl.modelIndex,
                                KEY_MODEL_COUNT to dl.modelCount,
                                KEY_MODEL_ID to dl.currentModelId,
                                KEY_BYTES_DONE to dl.bytesDone,
                                KEY_BYTES_TOTAL to dl.bytesTotal,
                            ),
                        )
                        manager.notify(
                            notificationId,
                            buildNotification(
                                title = title,
                                text = applicationContext.getString(R.string.pdf_ocr_downloading_models, pct),
                                progressMax = 100,
                                progressCurrent = pct,
                            ),
                        )
                    }
                }
            }

            lastPostedMs = 0L
            lastPercent = -1
            var lastStage: PdfOcrStage? = null

            // Only from here on: a download may be interrupted as often as it likes.
            if (!guard.mayStart(jobId)) {
                return failureData(jobId, title, applicationContext.getString(R.string.ocr_stopped_app))
            }
            container.pdfOcrPipeline.processPdf(
                pdfFile = pdfFile,
                workDir = workDir,
                outputEpub = outputEpub,
                title = title,
                sourceHash = sourceHash,
            ) { progress ->
                guard.progressed(jobId, progress.completedPages)
                val now = System.currentTimeMillis()
                val stageChanged = progress.stage != lastStage
                val done = progress.completedPages == progress.totalPages && progress.totalPages > 0
                if (stageChanged || done || now - lastPostedMs >= POST_INTERVAL_MS) {
                    lastPostedMs = now
                    lastStage = progress.stage
                    setProgress(
                        workDataOf(
                            KEY_JOB_ID to jobId,
                            KEY_TITLE to title,
                            KEY_PHASE to PHASE_RUNNING,
                            KEY_STAGE to progress.stage.name,
                            KEY_COMPLETED_PAGES to progress.completedPages,
                            KEY_TOTAL_PAGES to progress.totalPages,
                            KEY_ETA_SECONDS to (progress.estimatedSecondsRemaining ?: -1),
                        ),
                    )
                    val text = when (progress.stage) {
                        PdfOcrStage.PREPARING -> applicationContext.getString(R.string.pdf_ocr_preparing)
                        PdfOcrStage.RECOGNIZING_PAGES -> applicationContext.getString(
                            R.string.pdf_ocr_page_progress,
                            progress.completedPages.coerceAtLeast(1).coerceAtMost(progress.totalPages.coerceAtLeast(1)),
                            progress.totalPages.coerceAtLeast(pageCount.coerceAtLeast(1)),
                        )
                        PdfOcrStage.ASSEMBLING_EPUB -> applicationContext.getString(R.string.pdf_ocr_assembling)
                        PdfOcrStage.DONE -> applicationContext.getString(R.string.pdf_ocr_ready)
                    }
                    val (max, cur) = if (progress.stage == PdfOcrStage.RECOGNIZING_PAGES && progress.totalPages > 0) {
                        progress.totalPages to progress.completedPages
                    } else {
                        0 to 0
                    }
                    manager.notify(notificationId, buildNotification(title, text, max, cur))
                }
            }

            val displayName = if (title.endsWith(".epub", ignoreCase = true)) title else "$title.epub"
            val imported = container.bookImporter.importGeneratedEpub(
                epubFile = outputEpub,
                sourceHash = sourceHash,
                displayName = displayName,
                source = BookSource.FILE,
                sourceId = null,
            )

            return when (imported) {
                is BookImporter.Result.Added -> {
                    val book = container.bookImporter.restoreFor(imported.book)
                    cleanupCompleted(workDir, pdfFile)
                    postFinishedNotification(
                        jobId = jobId,
                        title = book.title,
                        message = applicationContext.getString(R.string.pdf_ocr_ready),
                    )
                    Result.success(
                        workDataOf(
                            KEY_JOB_ID to jobId,
                            KEY_TITLE to book.title,
                            KEY_BOOK_ID to book.id,
                            KEY_ENDED_AT to System.currentTimeMillis(),
                        ),
                    )
                }
                is BookImporter.Result.AlreadyInLibrary -> {
                    cleanupCompleted(workDir, pdfFile)
                    postFinishedNotification(
                        jobId = jobId,
                        title = imported.book.title,
                        message = applicationContext.getString(R.string.pdf_ocr_ready),
                    )
                    Result.success(
                        workDataOf(
                            KEY_JOB_ID to jobId,
                            KEY_TITLE to imported.book.title,
                            KEY_BOOK_ID to imported.book.id,
                            KEY_ENDED_AT to System.currentTimeMillis(),
                        ),
                    )
                }
                BookImporter.Result.NoSpace ->
                    failureData(jobId, title, applicationContext.getString(R.string.download_failed_no_space))
                BookImporter.Result.TooLarge ->
                    failureData(jobId, title, applicationContext.getString(R.string.pdf_ocr_too_large))
                else ->
                    failureData(jobId, title, applicationContext.getString(R.string.pdf_ocr_import_failed))
            }
        } catch (e: CancellationException) {
            // Keep workDir checkpoint intact so resuming picks up at the next uncompleted page.
            val byApp = stopReason == WorkInfo.STOP_REASON_CANCELLED_BY_APP
            Log.i(TAG, "PDF OCR job $jobId cancelled (byApp=$byApp); checkpoints kept in ${workDir.name}")
            throw e
        } catch (e: Throwable) {
            // Too little memory is an Error. Keep workDir checkpoint intact for retry/resume.
            Log.w(TAG, "PDF OCR job $jobId failed", e)
            return failureData(jobId, title, pdfOcrFailureText(e))
        } finally {
            guard.ended()
        }
    }

    private fun cleanupCompleted(workDir: File, pdfFile: File) {
        runCatching { workDir.deleteRecursively() }
        val pendingDir = pendingPdfDir(applicationContext)
        val isPendingCopy = runCatching {
            pdfFile.canonicalFile.parentFile == pendingDir.canonicalFile
        }.getOrDefault(false)
        if (isPendingCopy) {
            runCatching { pdfFile.delete() }
        }
    }

    private fun failureData(jobId: String, title: String, message: String): Result {
        postFinishedNotification(jobId, title, message)
        return Result.failure(
            workDataOf(
                KEY_JOB_ID to jobId,
                KEY_TITLE to title,
                KEY_ERROR to message,
                KEY_ENDED_AT to System.currentTimeMillis(),
            ),
        )
    }

    private suspend fun runInForeground(
        notificationId: Int,
        title: String,
        text: String,
        progressMax: Int,
        progressCurrent: Int,
    ) {
        try {
            val notification = buildNotification(title, text, progressMax, progressCurrent)
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ForegroundInfo(notificationId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            } else {
                ForegroundInfo(notificationId, notification)
            }
            setForeground(info)
        } catch (_: IllegalStateException) {
            // Android 12+ refuses foreground service start while backgrounded; continue as normal work.
        }
    }

    private fun ensureChannel(): String {
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                applicationContext.getString(R.string.notification_channel_pdf_ocr),
                NotificationManager.IMPORTANCE_LOW,
            ),
        )
        return CHANNEL_ID
    }

    private fun buildNotification(
        title: String,
        text: String,
        progressMax: Int,
        progressCurrent: Int,
    ): Notification {
        val context = applicationContext
        return NotificationCompat.Builder(context, ensureChannel())
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.pdf_ocr_notification_title, title))
            .setContentText(text)
            .setProgress(progressMax, progressCurrent, progressMax <= 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(
                0,
                context.getString(R.string.action_cancel),
                WorkManager.getInstance(context).createCancelPendingIntent(id),
            )
            .build()
    }

    private fun postFinishedNotification(jobId: String, title: String, message: String) {
        val context = applicationContext
        val open = context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
            PendingIntent.getActivity(
                context,
                0,
                it,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        }
        val notification = NotificationCompat.Builder(context, ensureChannel())
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        context.getSystemService(NotificationManager::class.java)
            .notify(notificationIdFor(jobId) + 1, notification)
    }

    companion object {
        private const val TAG = "Honmani.ocr.worker"
        private val oneAtATime = Mutex()
        private const val CHANNEL_ID = "pdf_ocr"
        private const val OUTPUT_EPUB_NAME = "output.epub"
        private const val POST_INTERVAL_MS = 500L

        const val KEY_JOB_ID = "job_id"
        const val KEY_PDF_PATH = "pdf_path"
        const val KEY_TITLE = "title"
        const val KEY_SOURCE_HASH = "source_hash"
        const val KEY_PAGE_COUNT = "page_count"
        const val KEY_PHASE = "phase"
        const val KEY_MODEL_INDEX = "model_index"
        const val KEY_MODEL_COUNT = "model_count"
        const val KEY_MODEL_ID = "model_id"
        const val KEY_BYTES_DONE = "bytes_done"
        const val KEY_BYTES_TOTAL = "bytes_total"
        const val KEY_STAGE = "stage"
        const val KEY_COMPLETED_PAGES = "completed_pages"
        const val KEY_TOTAL_PAGES = "total_pages"
        const val KEY_ETA_SECONDS = "eta_seconds"
        const val KEY_BOOK_ID = "book_id"
        const val KEY_ERROR = "error"
        const val KEY_ENDED_AT = "ended_at"

        const val PHASE_DOWNLOADING = "downloading"
        const val PHASE_RUNNING = "running"

        fun pendingPdfDir(context: Context): File = File(context.noBackupFilesDir, "pdf-ocr-pending")

        fun jobsDir(context: Context): File = File(context.noBackupFilesDir, "pdf-ocr-jobs")

        fun jobWorkDir(context: Context, jobId: String): File {
            val safe = jobId.replace(Regex("[^A-Za-z0-9_-]"), "_").take(64).ifEmpty { "job" }
            return File(jobsDir(context), safe)
        }

        fun inputData(
            jobId: String,
            pdfFile: File,
            title: String,
            sourceHash: String,
            pageCount: Int,
        ): Data = workDataOf(
            KEY_JOB_ID to jobId,
            KEY_PDF_PATH to pdfFile.absolutePath,
            KEY_TITLE to title,
            KEY_SOURCE_HASH to sourceHash,
            KEY_PAGE_COUNT to pageCount,
        )

        private fun notificationIdFor(jobId: String): Int =
            ("pdf-ocr:$jobId").hashCode() and 0x7FFFFFFE
    }
}
