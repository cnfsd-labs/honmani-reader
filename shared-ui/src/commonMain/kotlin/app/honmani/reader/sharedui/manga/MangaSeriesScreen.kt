/*
 * Copyright (C) 2026 CNFSD Labs
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package app.honmani.reader.sharedui.manga

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.honmani.reader.data.manga.MangaChapter
import app.honmani.reader.data.manga.MangaOcrJobState
import app.honmani.reader.data.manga.MangaOcrJobStatus
import app.honmani.reader.data.manga.MangaReadStatus
import app.honmani.reader.data.manga.MangaReadingMode
import app.honmani.reader.data.manga.MangaSeries
import app.honmani.reader.data.manga.MangaSeriesSummary
import app.honmani.reader.platform.HonmaniLog
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.LocalPlatformActions
import app.honmani.reader.sharedui.platform.LocalSharedEInk
import app.honmani.reader.sharedui.platform.PlatformBackHandler
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val SERIES_TAG = "Honmani.manga.series"

/**
 * Series and chapter browser showing downloaded chapters upfront with status/OCR actions and a
 * collapsible section for chapters previously read and removed from disk (e.g. Mihon auto-delete).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MangaSeriesScreen(
    seriesId: String,
    onBack: () -> Unit,
    onOpenChapter: (seriesId: String, chapterKey: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    PlatformBackHandler(onBack = onBack)

    val container = LocalHonmaniContainer.current
    val actions = LocalPlatformActions.current
    val eInk = LocalSharedEInk.current
    val scope = rememberCoroutineScope()

    val store = container.mangaLibraryStore
    val snapshot by store.state.collectAsState()
    val ocrJob by container.mangaOcrScheduler.state.collectAsState()
    val mangaOcrInstalled by container.mangaOcrModelStore.isInstalled.collectAsState()
    val dataDir = remember(store) { store.storeFile.parentFile }

    val series = remember(snapshot, seriesId) { store.seriesById(seriesId) }
    val allChapters = remember(snapshot, seriesId) { store.chaptersOf(seriesId) }
    val summary = remember(snapshot, seriesId) { store.summary(seriesId) }
    val continueChapter = remember(snapshot, seriesId) { store.nextChapterToContinue(seriesId) }

    val downloadedChapters = remember(allChapters) { allChapters.filter { it.isDownloaded } }
    val removedChapters = remember(allChapters) { allChapters.filter { !it.isDownloaded } }
    val mihonInstalled = remember(actions) { actions.isMihonInstalled() }

    var showRemovedSection by rememberSaveable(seriesId) { mutableStateOf(false) }
    var showModeMenu by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    // Cache page counts per chapter key, refreshed whenever chapters or OCR job status changes.
    val cachedCounts by produceState<Map<String, Int>>(
        initialValue = emptyMap(),
        key1 = downloadedChapters,
        key2 = ocrJob.status,
        key3 = ocrJob.completedPages,
    ) {
        value = withContext(Dispatchers.IO) {
            downloadedChapters.associate { ch ->
                ch.canonicalChapterKey to container.mangaOcrCache.cachedPageCount(
                    seriesId = seriesId,
                    chapterKey = ch.canonicalChapterKey,
                )
            }
        }
    }

    fun startChapterOcr(chapter: MangaChapter) {
        if (!mangaOcrInstalled) {
            scope.launch {
                snackbarHostState.showSnackbar("Reading the text needs the Manga OCR models: download them in Settings first.")
            }
            return
        }
        scope.launch {
            val opened = withContext(Dispatchers.IO) {
                runCatching {
                    openChapterInPlace(
                        chapter = chapter,
                        watchedFolders = store.watchedFolders(),
                        actions = actions,
                    )
                }.onFailure {
                    HonmaniLog.w(SERIES_TAG, "Could not open chapter for OCR", it)
                }.getOrNull()
            }
            if (opened == null || opened.source.pageCount <= 0) {
                opened?.close()
                snackbarHostState.showSnackbar("Could not open chapter pages for OCR.")
                return@launch
            }
            val rightToLeft = series?.readingMode != MangaReadingMode.LTR_PAGED
            container.mangaOcrScheduler.enqueue(
                seriesId = seriesId,
                chapterKey = chapter.canonicalChapterKey,
                chapterTitle = chapter.title,
                pageCount = opened.source.pageCount,
                pageLoader = { pageIndex ->
                    withContext(Dispatchers.IO) {
                        runCatching { opened.source.decodePage(pageIndex) }.getOrNull()
                    }
                },
                mokuroPages = opened.mokuroPages,
                rightToLeft = rightToLeft,
            )
            // Ensure chapter archive/handle closes cleanly once the background OCR job ends.
            container.applicationScope.launch {
                try {
                    container.mangaOcrScheduler.state.first { state ->
                        state.status != MangaOcrJobStatus.RUNNING ||
                            state.seriesId != seriesId ||
                            state.chapterKey != chapter.canonicalChapterKey
                    }
                } finally {
                    runCatching { opened.close() }
                }
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                        )
                    }
                },
                title = {
                    Text(
                        text = series?.title ?: "Series",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                actions = {
                    if (series != null) {
                        Box {
                            TextButton(onClick = { showModeMenu = true }) {
                                Text(MangaViewerState.readingModeShortLabel(series.readingMode))
                            }
                            DropdownMenu(
                                expanded = showModeMenu,
                                onDismissRequest = { showModeMenu = false },
                            ) {
                                for (mode in MangaReadingMode.entries) {
                                    DropdownMenuItem(
                                        text = { Text(MangaViewerState.readingModeLabel(mode)) },
                                        trailingIcon = if (series.readingMode == mode) {
                                            {
                                                Icon(
                                                    imageVector = Icons.Filled.Check,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                            }
                                        } else {
                                            null
                                        },
                                        onClick = {
                                            showModeMenu = false
                                            store.setReadingMode(seriesId, mode)
                                        },
                                    )
                                }
                            }
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        if (series == null) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Series not found", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(onClick = onBack) { Text("Back to shelf") }
                }
            }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "series-header") {
                MangaSeriesHeaderCard(
                    series = series,
                    summary = summary,
                    continueChapter = continueChapter,
                    showOpenMihon = mihonInstalled && continueChapter == null,
                    dataDir = dataDir,
                    eInk = eInk,
                    onContinue = { ch -> onOpenChapter(seriesId, ch.canonicalChapterKey) },
                    onOpenMihon = {
                        if (!actions.openMihonApp()) {
                            scope.launch { snackbarHostState.showSnackbar("Could not launch Mihon.") }
                        }
                    },
                )
            }

            if (ocrJob.status == MangaOcrJobStatus.FAILED && ocrJob.seriesId == seriesId) {
                item(key = "ocr-error") {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(12.dp),
                        ) {
                            Text(
                                text = "OCR failed: ${ocrJob.errorMessage ?: "unknown error"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = { container.mangaOcrScheduler.dismissFinished() }) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Dismiss",
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                )
                            }
                        }
                    }
                }
            }

            item(key = "downloaded-heading") {
                Text(
                    text = "Downloaded chapters (${downloadedChapters.size})",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }

            if (downloadedChapters.isEmpty()) {
                item(key = "no-downloaded") {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "No chapters currently on this device.",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            if (mihonInstalled) {
                                OutlinedButton(
                                    onClick = {
                                        if (!actions.openMihonApp()) {
                                            scope.launch {
                                                snackbarHostState.showSnackbar("Could not launch Mihon.")
                                            }
                                        }
                                    },
                                ) {
                                    Text("Open Mihon")
                                }
                            }
                        }
                    }
                }
            } else {
                items(
                    items = downloadedChapters,
                    key = { "dl-${it.canonicalChapterKey}" },
                ) { chapter ->
                    val isRunningThis = ocrJob.status == MangaOcrJobStatus.RUNNING &&
                        ocrJob.seriesId == seriesId &&
                        ocrJob.chapterKey == chapter.canonicalChapterKey
                    val cachedPages = cachedCounts[chapter.canonicalChapterKey] ?: 0
                    DownloadedChapterRow(
                        chapter = chapter,
                        ocrJob = ocrJob,
                        isOcrRunningThis = isRunningThis,
                        cachedPages = cachedPages,
                        eInk = eInk,
                        onOpen = { onOpenChapter(seriesId, chapter.canonicalChapterKey) },
                        onToggleRead = {
                            val next = if (chapter.status == MangaReadStatus.COMPLETED) {
                                MangaReadStatus.UNREAD
                            } else {
                                MangaReadStatus.COMPLETED
                            }
                            store.markChapterStatus(seriesId, chapter.canonicalChapterKey, next)
                        },
                        onStartOcr = { startChapterOcr(chapter) },
                        onCancelOcr = {
                            container.mangaOcrScheduler.cancel(seriesId, chapter.canonicalChapterKey)
                        },
                    )
                }
            }

            if (removedChapters.isNotEmpty()) {
                item(key = "removed-toggle") {
                    Spacer(Modifier.height(6.dp))
                    HorizontalDivider()
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { showRemovedSection = !showRemovedSection }
                            .padding(vertical = 10.dp, horizontal = 4.dp),
                    ) {
                        Text(
                            text = "Read & removed from device (${removedChapters.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            imageVector = if (showRemovedSection) {
                                Icons.Filled.KeyboardArrowUp
                            } else {
                                Icons.Filled.KeyboardArrowDown
                            },
                            contentDescription = if (showRemovedSection) "Collapse" else "Expand",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                if (showRemovedSection) {
                    items(
                        items = removedChapters,
                        key = { "rm-${it.canonicalChapterKey}" },
                    ) { chapter ->
                        RemovedChapterHistoryRow(
                            chapter = chapter,
                            onToggleRead = {
                                val next = if (chapter.status == MangaReadStatus.COMPLETED) {
                                    MangaReadStatus.UNREAD
                                } else {
                                    MangaReadStatus.COMPLETED
                                }
                                store.markChapterStatus(seriesId, chapter.canonicalChapterKey, next)
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MangaSeriesHeaderCard(
    series: MangaSeries,
    summary: MangaSeriesSummary,
    continueChapter: MangaChapter?,
    showOpenMihon: Boolean,
    dataDir: File?,
    eInk: Boolean,
    onContinue: (MangaChapter) -> Unit,
    onOpenMihon: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(
            1.dp,
            if (eInk) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.Top,
        ) {
            MangaCoverThumbnail(
                series = series,
                dataDir = dataDir,
                modifier = Modifier
                    .width(96.dp)
                    .aspectRatio(0.7f)
                    .clip(RoundedCornerShape(10.dp)),
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = series.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    series.sourceName?.takeIf { it.isNotBlank() }?.let { source ->
                        SmallBadge(text = source)
                    }
                    SmallBadge(text = MangaViewerState.readingModeShortLabel(series.readingMode))
                }
                Text(
                    text = "${summary.readCount} read · ${summary.downloadedCount} downloaded",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(2.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (continueChapter != null) {
                        Button(
                            onClick = { onContinue(continueChapter) },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(MangaViewerState.continueLabel(summary, continueChapter))
                        }
                    }
                    if (showOpenMihon) {
                        OutlinedButton(
                            onClick = onOpenMihon,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Text("Open Mihon")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadedChapterRow(
    chapter: MangaChapter,
    ocrJob: MangaOcrJobState,
    isOcrRunningThis: Boolean,
    cachedPages: Int,
    eInk: Boolean,
    onOpen: () -> Unit,
    onToggleRead: () -> Unit,
    onStartOcr: () -> Unit,
    onCancelOcr: () -> Unit,
) {
    val isCompleted = chapter.status == MangaReadStatus.COMPLETED
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (eInk) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onOpen),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = chapter.title,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (isCompleted) FontWeight.Normal else FontWeight.Medium,
                        color = if (isCompleted) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = formatChapterStatus(chapter),
                            style = MaterialTheme.typography.labelMedium,
                            color = when (chapter.status) {
                                MangaReadStatus.IN_PROGRESS -> MaterialTheme.colorScheme.primary
                                MangaReadStatus.COMPLETED -> MaterialTheme.colorScheme.onSurfaceVariant
                                MangaReadStatus.UNREAD -> MaterialTheme.colorScheme.secondary
                            },
                        )
                        if (chapter.mokuroHandle != null) {
                            SmallBadge(text = "Mokuro")
                        } else if (cachedPages > 0) {
                            val badge = if (chapter.pageCount > 0) {
                                "OCR $cachedPages/${chapter.pageCount}"
                            } else {
                                "OCR cached"
                            }
                            SmallBadge(text = badge)
                        }
                    }
                }

                IconButton(onClick = onToggleRead) {
                    Icon(
                        imageVector = if (isCompleted) Icons.Filled.CheckCircle else Icons.Filled.Check,
                        contentDescription = if (isCompleted) "Mark unread" else "Mark read",
                        tint = if (isCompleted) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }

            if (isOcrRunningThis) {
                val fraction = if (ocrJob.totalPages > 0) {
                    (ocrJob.completedPages.toFloat() / ocrJob.totalPages.toFloat()).coerceIn(0f, 1f)
                } else {
                    0f
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        LinearProgressIndicator(
                            progress = { fraction },
                            modifier = Modifier.fillMaxWidth(),
                            drawStopIndicator = {},
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "OCR page ${ocrJob.completedPages}/${ocrJob.totalPages}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    OutlinedButton(
                        onClick = onCancelOcr,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text("Cancel", style = MaterialTheme.typography.labelMedium)
                    }
                }
            } else if (chapter.mokuroHandle == null) {
                val fullyCached = chapter.pageCount > 0 && cachedPages >= chapter.pageCount
                if (!fullyCached) {
                    Row(
                        horizontalArrangement = Arrangement.End,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        FilledTonalButton(
                            onClick = onStartOcr,
                            enabled = ocrJob.status != MangaOcrJobStatus.RUNNING,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = if (cachedPages > 0) "Finish OCR" else "OCR chapter",
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RemovedChapterHistoryRow(
    chapter: MangaChapter,
    onToggleRead: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = chapter.title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = formatChapterStatus(chapter),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
            )
        }
        IconButton(onClick = onToggleRead) {
            Icon(
                imageVector = if (chapter.status == MangaReadStatus.COMPLETED) {
                    Icons.Filled.CheckCircle
                } else {
                    Icons.Filled.Check
                },
                contentDescription = if (chapter.status == MangaReadStatus.COMPLETED) {
                    "Mark unread"
                } else {
                    "Mark read"
                },
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SmallBadge(text: String) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

private fun formatChapterStatus(chapter: MangaChapter): String = when (chapter.status) {
    MangaReadStatus.UNREAD -> "Unread"
    MangaReadStatus.IN_PROGRESS -> {
        val current = chapter.lastPage + 1
        if (chapter.pageCount > 0) "Page $current/${chapter.pageCount}" else "Page $current"
    }
    MangaReadStatus.COMPLETED -> "Read"
}
