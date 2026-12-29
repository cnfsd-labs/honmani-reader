/*
 * Copyright (C) 2026 CNFSD Labs
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package app.honmani.reader.data.manga

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ForegroundInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import app.honmani.reader.HonmaniApplication
import app.honmani.reader.R
import app.honmani.reader.data.library.DocumentTree
import app.honmani.reader.data.library.ResolverDocumentTree
import app.honmani.reader.data.ocr.JobCrashGuard
import app.honmani.reader.data.readBytesAtMost
import java.io.File
import kotlin.coroutines.cancellation.CancellationException

/**
 * Optional full-chapter background OCR worker for manga chapters. Opens the chapter strictly in
 * place via local file or SAF [ResolverDocumentTree] (zero chapter copying), writes per-page OCR
 * results into [MangaOcrCache], and posts a foreground progress notification with a Cancel action.
 */
class MangaOcrWorker(
    context: Context,
    parameters: WorkerParameters,
) : CoroutineWorker(context, parameters) {

    override suspend fun doWork(): Result {
        val seriesId = inputData.getString(KEY_SERIES_ID)?.takeIf { it.isNotBlank() } ?: return Result.failure()
        val chapterKey = inputData.getString(KEY_CHAPTER_KEY)?.takeIf { it.isNotBlank() } ?: return Result.failure()
        val chapterTitle = inputData.getString(KEY_CHAPTER_TITLE)?.takeIf { it.isNotBlank() } ?: chapterKey
        val rightToLeft = inputData.getBoolean(KEY_RIGHT_TO_LEFT, true)

        val container = (applicationContext as HonmaniApplication).container
        val snapshot = container.mangaLibraryStore.state.value
        val chapter = snapshot.chapters.firstOrNull {
            it.seriesId == seriesId && it.canonicalChapterKey == chapterKey
        } ?: return failure(seriesId, chapterKey, chapterTitle, applicationContext.getString(R.string.manga_ocr_chapter_missing))

        val opened = openChapterInPlace(chapter, snapshot.watchedFolders)
            ?: return failure(seriesId, chapterKey, chapterTitle, applicationContext.getString(R.string.manga_ocr_chapter_missing))

        val totalPages = inputData.getInt(KEY_PAGE_COUNT, 0).takeIf { it in 1 until opened.source.pageCount } ?: opened.source.pageCount
        // Only for the level on the cover: nobody asked for it, so it is not announced.
        val quiet = WorkManagerMangaOcrScheduler.IN_ADVANCE_TAG in tags && !container.mangaShelfSettings.readAhead.value
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        val notificationId = notificationIdFor(seriesId, chapterKey)
        var lastPostedMs = 0L

        val job = "$seriesId/$chapterKey"
        val guard = JobCrashGuard.of(applicationContext, "manga")
        if (!guard.mayStart(job)) {
            runCatching { opened.source.close() }
            return failure(seriesId, chapterKey, chapterTitle, applicationContext.getString(R.string.ocr_stopped_app))
        }

        try {
            // A job taken up again after a restart of the app: the series page needs these for its Cancel button.
            setProgress(
                workDataOf(
                    KEY_SERIES_ID to seriesId,
                    KEY_CHAPTER_KEY to chapterKey,
                    KEY_CHAPTER_TITLE to chapterTitle,
                    KEY_COMPLETED_PAGES to 0,
                    KEY_TOTAL_PAGES to totalPages,
                ),
            )
            if (!quiet) runInForeground(
                notificationId = notificationId,
                chapterTitle = chapterTitle,
                completed = 0,
                total = totalPages,
            )

            container.mangaPageOcrService.ocrChapter(
                seriesId = seriesId,
                chapterKey = chapterKey,
                pageCount = totalPages,
                pageLoader = { idx -> opened.source.decodePage(idx, maxDimension = OCR_MAX_DIMENSION) },
                mokuroPages = opened.mokuroPages,
                rightToLeft = rightToLeft,
                onProgress = { completed, total ->
                    guard.progressed(job, completed)
                    val now = System.currentTimeMillis()
                    if (completed == total || now - lastPostedMs >= POST_INTERVAL_MS) {
                        lastPostedMs = now
                        setProgress(
                            workDataOf(
                                KEY_SERIES_ID to seriesId,
                                KEY_CHAPTER_KEY to chapterKey,
                                KEY_CHAPTER_TITLE to chapterTitle,
                                KEY_COMPLETED_PAGES to completed,
                                KEY_TOTAL_PAGES to total,
                            ),
                        )
                        if (!quiet) manager.notify(
                            notificationId,
                            buildNotification(chapterTitle, completed, total),
                        )
                    }
                },
            )

            return Result.success(
                workDataOf(
                    KEY_SERIES_ID to seriesId,
                    KEY_CHAPTER_KEY to chapterKey,
                    KEY_CHAPTER_TITLE to chapterTitle,
                    KEY_COMPLETED_PAGES to totalPages,
                    KEY_TOTAL_PAGES to totalPages,
                ),
            )
        } catch (e: CancellationException) {
            Log.i(TAG, "Manga OCR cancelled for $seriesId/$chapterKey")
            throw e
        } catch (e: Throwable) {
            // Too little memory is an Error.
            Log.w(TAG, "Manga OCR failed for $seriesId/$chapterKey", e)
            if (!container.mangaOcrModelStore.checkInstalled()) {
                return failure(seriesId, chapterKey, chapterTitle, applicationContext.getString(R.string.ocr_models_missing))
            }
            val msg = e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
            return failure(seriesId, chapterKey, chapterTitle, msg)
        } finally {
            guard.ended()
            runCatching { opened.source.close() }
            manager.cancel(notificationId)
        }
    }

    private data class InPlaceChapter(
        val source: MangaChapterSource,
        val mokuroPages: Map<Int, MangaPageOcr>,
    )

    private fun openChapterInPlace(
        chapter: MangaChapter,
        watchedFolders: List<MangaWatchedFolder>,
    ): InPlaceChapter? {
        val fileHandle = chapter.fileHandle ?: return null
        val localFile = resolveLocalFile(fileHandle)
        if (localFile != null) {
            val source = when {
                chapter.isArchive && localFile.isFile -> MangaArchive.openArchive(localFile)
                !chapter.isArchive && localFile.isDirectory -> MangaArchive.openLooseFolder(localFile)
                localFile.isFile -> MangaArchive.openArchive(localFile)
                localFile.isDirectory -> MangaArchive.openLooseFolder(localFile)
                else -> return null
            }
            val mokuro = loadLocalMokuro(chapter.mokuroHandle, source)
            return InPlaceChapter(source, mokuro)
        }

        val folder = watchedFolders.firstOrNull { it.id == chapter.watchedFolderId } ?: return null
        val tree = try {
            ResolverDocumentTree(applicationContext.contentResolver, Uri.parse(folder.treeHandle))
        } catch (_: IllegalArgumentException) {
            return null
        }
        val entryId = findEntryIdByHandle(tree, fileHandle, chapter.sourceFolderId) ?: return null
        val source = if (chapter.isArchive) {
            MangaArchive.openTreeArchive(tree, entryId)
        } else {
            MangaArchive.openLooseFolder(tree, entryId)
        }
        val mokuro = loadTreeMokuro(
            tree = tree,
            mokuroHandle = chapter.mokuroHandle,
            seriesFolderId = chapter.sourceFolderId,
            chapterFolderId = if (chapter.isArchive) null else entryId,
            source = source,
        )
        return InPlaceChapter(source, mokuro)
    }

    private fun resolveLocalFile(handle: String?): File? {
        if (handle.isNullOrBlank()) return null
        if (handle.startsWith("content://") || handle.startsWith("file://")) return null
        return File(handle).takeIf { it.exists() }
    }

    private fun loadLocalMokuro(mokuroHandle: String?, source: MangaChapterSource): Map<Int, MangaPageOcr> {
        val file = resolveLocalFile(mokuroHandle) ?: return emptyMap()
        if (!file.isFile) return emptyMap()
        return runCatching {
            val text = file.inputStream().use {
                it.readBytesAtMost(MokuroParser.MAX_MOKURO_BYTES).toString(Charsets.UTF_8)
            }
            MokuroParser.parseMapped(text, source.pages.map { it.name })
        }.getOrDefault(emptyMap())
    }

    private fun loadTreeMokuro(
        tree: DocumentTree,
        mokuroHandle: String?,
        seriesFolderId: String?,
        chapterFolderId: String?,
        source: MangaChapterSource,
    ): Map<Int, MangaPageOcr> {
        if (mokuroHandle.isNullOrBlank()) return emptyMap()
        resolveLocalFile(mokuroHandle)?.takeIf { it.isFile }?.let {
            return loadLocalMokuro(mokuroHandle, source)
        }
        val entryId = findEntryIdByHandle(tree, mokuroHandle, seriesFolderId)
            ?: chapterFolderId?.let { findEntryIdByHandle(tree, mokuroHandle, it) }
            ?: return emptyMap()
        return runCatching {
            val text = tree.open(entryId)?.use {
                it.readBytesAtMost(MokuroParser.MAX_MOKURO_BYTES).toString(Charsets.UTF_8)
            } ?: return emptyMap()
            MokuroParser.parseMapped(text, source.pages.map { it.name })
        }.getOrDefault(emptyMap())
    }

    private fun findEntryIdByHandle(
        tree: DocumentTree,
        targetHandle: String,
        preferredParentId: String?,
        maxDepth: Int = 4,
    ): String? {
        if (!preferredParentId.isNullOrEmpty()) {
            val direct = tree.children(preferredParentId)
            if (direct != null) {
                for (child in direct) {
                    val h = runCatching { tree.handleOf(child.id) }.getOrNull()
                    if (h == targetHandle) return child.id
                }
            }
        }
        val queue = ArrayDeque<Pair<String, Int>>()
        queue.add(tree.rootId to 0)
        while (queue.isNotEmpty()) {
            val (folderId, depth) = queue.removeFirst()
            val children = tree.children(folderId) ?: continue
            for (child in children) {
                val h = runCatching { tree.handleOf(child.id) }.getOrNull()
                if (h == targetHandle) return child.id
                if (child.isFolder && depth < maxDepth) {
                    queue.add(child.id to (depth + 1))
                }
            }
        }
        return null
    }

    private fun failure(
        seriesId: String,
        chapterKey: String,
        chapterTitle: String,
        message: String,
    ): Result = Result.failure(
        workDataOf(
            KEY_SERIES_ID to seriesId,
            KEY_CHAPTER_KEY to chapterKey,
            KEY_CHAPTER_TITLE to chapterTitle,
            KEY_ERROR to message,
        ),
    )

    private suspend fun runInForeground(
        notificationId: Int,
        chapterTitle: String,
        completed: Int,
        total: Int,
    ) {
        try {
            val notification = buildNotification(chapterTitle, completed, total)
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ForegroundInfo(notificationId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            } else {
                ForegroundInfo(notificationId, notification)
            }
            setForeground(info)
        } catch (_: IllegalStateException) {
            // Android 12+ refuses foreground service start from background; continue normally.
        }
    }

    private fun buildNotification(
        chapterTitle: String,
        completed: Int,
        total: Int,
    ): Notification {
        val context = applicationContext
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notification_channel_manga_ocr),
                NotificationManager.IMPORTANCE_LOW,
            ),
        )
        val text = if (total > 0) {
            context.getString(
                R.string.manga_ocr_page_progress,
                completed.coerceAtLeast(1).coerceAtMost(total),
                total,
            )
        } else {
            context.getString(R.string.pdf_ocr_preparing)
        }
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.manga_ocr_notification_title, chapterTitle))
            .setContentText(text)
            .setProgress(total.coerceAtLeast(0), completed.coerceAtLeast(0), total <= 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(
                0,
                context.getString(R.string.action_cancel),
                WorkManager.getInstance(context).createCancelPendingIntent(id),
            )
            .build()
    }

    companion object {
        private const val TAG = "Honmani.manga.ocr.worker"
        private const val CHANNEL_ID = "manga_ocr"
        private const val POST_INTERVAL_MS = 500L
        private const val OCR_MAX_DIMENSION = 1800

        const val KEY_SERIES_ID = "series_id"
        const val KEY_CHAPTER_KEY = "chapter_key"
        const val KEY_CHAPTER_TITLE = "chapter_title"
        const val KEY_PAGE_COUNT = "page_count"
        const val KEY_RIGHT_TO_LEFT = "right_to_left"
        const val KEY_COMPLETED_PAGES = "completed_pages"
        const val KEY_TOTAL_PAGES = "total_pages"
        const val KEY_ERROR = "error"

        fun inputData(
            seriesId: String,
            chapterKey: String,
            chapterTitle: String,
            pageCount: Int,
            rightToLeft: Boolean,
        ): Data = workDataOf(
            KEY_SERIES_ID to seriesId,
            KEY_CHAPTER_KEY to chapterKey,
            KEY_CHAPTER_TITLE to chapterTitle,
            KEY_PAGE_COUNT to pageCount,
            KEY_RIGHT_TO_LEFT to rightToLeft,
        )

        private fun notificationIdFor(seriesId: String, chapterKey: String): Int =
            ("manga-ocr:$seriesId:$chapterKey").hashCode() and 0x7FFFFFFE
    }
}
