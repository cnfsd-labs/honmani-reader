/*
 * Copyright (C) 2026 CNFSD Labs
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package app.honmani.reader.data.ocr

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * WorkManager-backed [PdfOcrScheduler] so scanned PDF -> EPUB OCR jobs survive backgrounding and
 * process death while exposing live [PdfOcrJobState] to the UI.
 */
class WorkManagerPdfOcrScheduler(
    context: Context,
    scope: CoroutineScope,
    workManagerProvider: () -> WorkManager = { WorkManager.getInstance(context) },
) : PdfOcrScheduler {
    private val workManager: WorkManager by lazy(workManagerProvider)

    private data class JobMeta(
        val jobId: String,
        val title: String,
        val pageCount: Int,
    )

    private val _state = MutableStateFlow<PdfOcrJobState>(PdfOcrJobState.Idle)
    override val state: StateFlow<PdfOcrJobState> = _state.asStateFlow()

    private val metaByJobId = ConcurrentHashMap<String, JobMeta>()

    @Volatile
    private var dismissedWorkId: UUID? = null

    @Volatile
    private var lastWorkId: UUID? = null

    init {
        scope.launch {
            var swept = false
            val manager = withContext(Dispatchers.IO) { workManager }
            manager.getWorkInfosByTagFlow(TAG).collect { infos ->
                if (!swept) {
                    swept = true
                    val toCome = infos.filter { !it.state.isFinished }.mapNotNull { it.jobId() }
                    launch(Dispatchers.IO) {
                        // The PDF's name starts with its job's id (see jobIdFor).
                        sweepAbandonedConversions(PdfOcrWorker.pendingPdfDir(context), PdfOcrWorker.jobsDir(context)) { file ->
                            toCome.any { file.name.startsWith(it) }
                        }
                    }
                }
                _state.value = mapWorkInfos(infos)
            }
        }
    }

    override fun enqueue(pdfFile: File, title: String, sourceHash: String, pageCount: Int) {
        // Key jobId deterministically by sourceHash so resuming a cancelled or failed PDF reuses
        // its checkpoint directory under <noBackupFilesDir>/pdf-ocr-jobs/<jobId>/.
        val jobId = jobIdFor(sourceHash)
        metaByJobId[jobId] = JobMeta(jobId = jobId, title = title, pageCount = pageCount)
        dismissedWorkId = null
        _state.value = PdfOcrJobState.Queued(jobId = jobId, title = title, pageCount = pageCount)

        val request = OneTimeWorkRequestBuilder<PdfOcrWorker>()
            .setInputData(PdfOcrWorker.inputData(jobId, pdfFile, title, sourceHash, pageCount))
            .addTag(TAG)
            .addTag(JOB_TAG_PREFIX + jobId)
            .build()
        workManager.enqueueUniqueWork(workName(jobId), ExistingWorkPolicy.REPLACE, request)
    }

    override fun cancel(jobId: String) {
        workManager.cancelUniqueWork(workName(jobId))
    }

    override fun dismissFinished() {
        val current = _state.value
        if (current is PdfOcrJobState.Completed || current is PdfOcrJobState.Failed) {
            dismissedWorkId = lastWorkId
            _state.value = PdfOcrJobState.Idle
            workManager.pruneWork()
        }
    }

    private fun WorkInfo.jobId(): String? = tags.firstOrNull { it.startsWith(JOB_TAG_PREFIX) }?.removePrefix(JOB_TAG_PREFIX)

    private fun mapWorkInfos(infos: List<WorkInfo>): PdfOcrJobState {
        if (infos.isEmpty()) return PdfOcrJobState.Idle
        val active = shownJob(infos, lastWorkId, dismissedWorkId) ?: return PdfOcrJobState.Idle
        lastWorkId = active.id

        val tagJobId = active.jobId()
        val progress = active.progress
        val output = active.outputData
        val jobId = progress.getString(PdfOcrWorker.KEY_JOB_ID)
            ?: output.getString(PdfOcrWorker.KEY_JOB_ID)
            ?: tagJobId
            ?: active.id.toString()
        val meta = metaByJobId[jobId]
        val title = progress.getString(PdfOcrWorker.KEY_TITLE)
            ?: output.getString(PdfOcrWorker.KEY_TITLE)
            ?: meta?.title
            ?: "PDF"

        return when (active.state) {
            WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED -> PdfOcrJobState.Queued(
                jobId = jobId,
                title = title,
                pageCount = meta?.pageCount ?: 0,
            )
            WorkInfo.State.RUNNING -> when (progress.getString(PdfOcrWorker.KEY_PHASE)) {
                PdfOcrWorker.PHASE_DOWNLOADING -> PdfOcrJobState.DownloadingModels(
                    jobId = jobId,
                    title = title,
                    progress = OcrDownloadProgress(
                        modelIndex = progress.getInt(PdfOcrWorker.KEY_MODEL_INDEX, 0),
                        modelCount = progress.getInt(PdfOcrWorker.KEY_MODEL_COUNT, OcrModelCatalog.models.size),
                        currentModelId = progress.getString(PdfOcrWorker.KEY_MODEL_ID).orEmpty(),
                        bytesDone = progress.getLong(PdfOcrWorker.KEY_BYTES_DONE, 0L),
                        bytesTotal = progress.getLong(PdfOcrWorker.KEY_BYTES_TOTAL, OcrModelCatalog.totalSizeBytes),
                    ),
                )
                else -> {
                    val stageName = progress.getString(PdfOcrWorker.KEY_STAGE)
                    val stage = PdfOcrStage.entries.firstOrNull { it.name == stageName } ?: PdfOcrStage.PREPARING
                    val eta = progress.getInt(PdfOcrWorker.KEY_ETA_SECONDS, -1).takeIf { it >= 0 }
                    PdfOcrJobState.Running(
                        jobId = jobId,
                        title = title,
                        progress = PdfOcrProgress(
                            stage = stage,
                            completedPages = progress.getInt(PdfOcrWorker.KEY_COMPLETED_PAGES, 0),
                            totalPages = progress.getInt(PdfOcrWorker.KEY_TOTAL_PAGES, meta?.pageCount ?: 0),
                            estimatedSecondsRemaining = eta,
                        ),
                    )
                }
            }
            WorkInfo.State.SUCCEEDED -> {
                if (active.id == dismissedWorkId) return PdfOcrJobState.Idle
                PdfOcrJobState.Completed(
                    jobId = jobId,
                    title = title,
                    bookId = output.getLong(PdfOcrWorker.KEY_BOOK_ID, 0L).takeIf { it > 0L },
                )
            }
            WorkInfo.State.CANCELLED -> {
                if (active.id == dismissedWorkId) return PdfOcrJobState.Idle
                PdfOcrJobState.Failed(
                    jobId = jobId,
                    title = title,
                    message = "Cancelled",
                    cancelled = true,
                )
            }
            WorkInfo.State.FAILED -> {
                if (active.id == dismissedWorkId) return PdfOcrJobState.Idle
                PdfOcrJobState.Failed(
                    jobId = jobId,
                    title = title,
                    message = output.getString(PdfOcrWorker.KEY_ERROR) ?: "OCR failed",
                    cancelled = false,
                )
            }
        }
    }

    companion object {
        const val TAG = "pdf-ocr"
        private const val JOB_TAG_PREFIX = "pdf-ocr-job:"

        /**
         * The conversion to show: one at work, else one waiting, else the one that ended last, which is the one shown
         * before ([lastShown]) or, after a restart, the one with the latest time. WorkManager keeps finished ones for
         * days and in no useful order.
         */
        internal fun shownJob(infos: List<WorkInfo>, lastShown: UUID?, dismissed: UUID?): WorkInfo? {
            // A running one without progress waits for the one before it.
            infos.firstOrNull { it.state == WorkInfo.State.RUNNING && it.progress.getString(PdfOcrWorker.KEY_PHASE) != null }?.let { return it }
            infos.firstOrNull { it.state == WorkInfo.State.RUNNING }?.let { return it }
            infos.firstOrNull { !it.state.isFinished }?.let { return it }
            val ended = infos.filter { it.id != dismissed }
            return ended.firstOrNull { it.id == lastShown }
                ?: ended.maxByOrNull { it.outputData.getLong(PdfOcrWorker.KEY_ENDED_AT, 0L) }
        }

        fun jobIdFor(sourceHash: String): String =
            sourceHash.replace(Regex("[^A-Za-z0-9_-]"), "").take(24).ifEmpty { "pdf" }

        fun workName(jobId: String): String = "pdf-ocr-$jobId"
    }
}
