/*
 * Copyright (C) 2026 CNFSD Labs
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package app.honmani.reader.data.manga

import kotlinx.coroutines.CompletableDeferred
import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import app.honmani.reader.data.ocr.RgbImage
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * WorkManager-backed [MangaOcrScheduler] running optional full-chapter OCR in a foreground
 * [MangaOcrWorker] without copying chapter media.
 */
class WorkManagerMangaOcrScheduler(
    context: Context,
    scope: CoroutineScope,
    workManagerProvider: () -> WorkManager = { WorkManager.getInstance(context) },
) : MangaOcrScheduler {
    private val workManager: WorkManager by lazy(workManagerProvider)

    private data class ActiveMeta(
        val seriesId: String,
        val chapterKey: String,
        val chapterTitle: String,
        val pageCount: Int,
    )

    private val _state = MutableStateFlow(MangaOcrJobState())
    override val state: StateFlow<MangaOcrJobState> = _state.asStateFlow()

    @Volatile
    private var activeMeta: ActiveMeta? = null

    @Volatile
    private var dismissedWorkId: UUID? = null

    @Volatile
    private var lastWorkId: UUID? = null

    /** A job handed to WorkManager that it has not told about yet. */
    @Volatile
    private var awaitedWorkId: UUID? = null

    private val known = CompletableDeferred<Unit>()

    override suspend fun ready() = known.await()

    init {
        scope.launch {
            val manager = withContext(Dispatchers.IO) { workManager }
            manager.getWorkInfosForUniqueWorkFlow(UNIQUE_WORK_NAME).collect { infos ->
                synchronized(this@WorkManagerMangaOcrScheduler) {
                    val awaited = awaitedWorkId
                    // Still about the job before the one just handed over.
                    if (awaited != null && infos.none { it.id == awaited }) return@synchronized
                    awaitedWorkId = null
                    _state.value = mapWorkInfos(infos)
                    known.complete(Unit)
                }
            }
        }
    }

    override fun enqueue(
        seriesId: String,
        chapterKey: String,
        chapterTitle: String,
        pageCount: Int,
        pageLoader: suspend (Int) -> RgbImage?,
        mokuroPages: Map<Int, MangaPageOcr>,
        rightToLeft: Boolean,
        inAdvance: Boolean,
    ): Boolean = synchronized(this) {
        if (inAdvance && _state.value.status == MangaOcrJobStatus.RUNNING) return false
        val meta = ActiveMeta(
            seriesId = seriesId,
            chapterKey = chapterKey,
            chapterTitle = chapterTitle,
            pageCount = pageCount.coerceAtLeast(0),
        )
        activeMeta = meta
        dismissedWorkId = null
        _state.value = MangaOcrJobState(
            status = MangaOcrJobStatus.RUNNING,
            seriesId = seriesId,
            chapterKey = chapterKey,
            chapterTitle = chapterTitle,
            completedPages = 0,
            totalPages = meta.pageCount,
            inAdvance = inAdvance,
        )
        val request = OneTimeWorkRequestBuilder<MangaOcrWorker>()
            .setInputData(
                MangaOcrWorker.inputData(
                    seriesId = seriesId,
                    chapterKey = chapterKey,
                    chapterTitle = chapterTitle,
                    pageCount = meta.pageCount,
                    rightToLeft = rightToLeft,
                ),
            )
            .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(inAdvance).build())
            .addTag(TAG)
            // Outlive the app, unlike activeMeta, and are there before the job has reported anything.
            .addTag(SERIES_TAG + seriesId)
            .addTag(CHAPTER_TAG + chapterKey)
            .apply { if (inAdvance) addTag(IN_ADVANCE_TAG) }
            .build()
        awaitedWorkId = request.id
        workManager.enqueueUniqueWork(UNIQUE_WORK_NAME, ExistingWorkPolicy.REPLACE, request)
        true
    }

    override fun cancel(seriesId: String?, chapterKey: String?) {
        val current = _state.value
        if (seriesId != null && current.seriesId != seriesId) return
        if (chapterKey != null && current.chapterKey != chapterKey) return
        workManager.cancelUniqueWork(UNIQUE_WORK_NAME)
        if (current.status == MangaOcrJobStatus.RUNNING) {
            _state.value = current.copy(status = MangaOcrJobStatus.CANCELLED)
        }
    }

    override fun dismissFinished() {
        if (_state.value.status != MangaOcrJobStatus.RUNNING) {
            dismissedWorkId = lastWorkId
            _state.value = MangaOcrJobState()
            workManager.pruneWork()
        }
    }

    private fun WorkInfo.tagged(kind: String): String? = tags.firstOrNull { it.startsWith(kind) }?.removePrefix(kind)

    private fun mapWorkInfos(infos: List<WorkInfo>): MangaOcrJobState {
        val info = infos.firstOrNull { it.state == WorkInfo.State.RUNNING }
            ?: infos.firstOrNull { it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.BLOCKED }
            ?: infos.lastOrNull()
            ?: return MangaOcrJobState()
        lastWorkId = info.id

        if (info.id == dismissedWorkId && info.state.isFinished) {
            return MangaOcrJobState()
        }

        val progress = info.progress
        val output = info.outputData
        val meta = activeMeta
        val seriesId = progress.getString(MangaOcrWorker.KEY_SERIES_ID)
            ?: output.getString(MangaOcrWorker.KEY_SERIES_ID)
            ?: info.tagged(SERIES_TAG)
            ?: meta?.seriesId
        val chapterKey = progress.getString(MangaOcrWorker.KEY_CHAPTER_KEY)
            ?: output.getString(MangaOcrWorker.KEY_CHAPTER_KEY)
            ?: info.tagged(CHAPTER_TAG)
            ?: meta?.chapterKey
        val chapterTitle = progress.getString(MangaOcrWorker.KEY_CHAPTER_TITLE)
            ?: output.getString(MangaOcrWorker.KEY_CHAPTER_TITLE)
            ?: meta?.chapterTitle
        val totalPages = progress.getInt(MangaOcrWorker.KEY_TOTAL_PAGES, -1).takeIf { it >= 0 }
            ?: output.getInt(MangaOcrWorker.KEY_TOTAL_PAGES, -1).takeIf { it >= 0 }
            ?: meta?.pageCount
            ?: 0

        return when (info.state) {
            WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED, WorkInfo.State.RUNNING -> MangaOcrJobState(
                inAdvance = IN_ADVANCE_TAG in info.tags,
                status = MangaOcrJobStatus.RUNNING,
                seriesId = seriesId,
                chapterKey = chapterKey,
                chapterTitle = chapterTitle,
                completedPages = progress.getInt(MangaOcrWorker.KEY_COMPLETED_PAGES, 0),
                totalPages = totalPages,
            )
            WorkInfo.State.SUCCEEDED -> MangaOcrJobState(
                status = MangaOcrJobStatus.COMPLETED,
                seriesId = seriesId,
                chapterKey = chapterKey,
                chapterTitle = chapterTitle,
                completedPages = output.getInt(MangaOcrWorker.KEY_COMPLETED_PAGES, totalPages),
                totalPages = totalPages,
            )
            WorkInfo.State.CANCELLED -> MangaOcrJobState(
                status = MangaOcrJobStatus.CANCELLED,
                seriesId = seriesId,
                chapterKey = chapterKey,
                chapterTitle = chapterTitle,
                completedPages = _state.value.completedPages,
                totalPages = totalPages,
            )
            WorkInfo.State.FAILED -> MangaOcrJobState(
                status = MangaOcrJobStatus.FAILED,
                seriesId = seriesId,
                chapterKey = chapterKey,
                chapterTitle = chapterTitle,
                completedPages = _state.value.completedPages,
                totalPages = totalPages,
                errorMessage = output.getString(MangaOcrWorker.KEY_ERROR) ?: "Manga OCR failed",
            )
        }
    }

    companion object {
        const val TAG = "manga-ocr"
        internal const val IN_ADVANCE_TAG = "manga-ocr-in-advance"
        private const val SERIES_TAG = "manga-ocr-series:"
        private const val CHAPTER_TAG = "manga-ocr-chapter:"
        private const val UNIQUE_WORK_NAME = "manga-ocr-chapter"
    }
}
