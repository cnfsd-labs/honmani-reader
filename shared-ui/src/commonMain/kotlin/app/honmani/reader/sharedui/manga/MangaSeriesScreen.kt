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
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.honmani.reader.sharedui.resources.manga_mode_for_new
import app.honmani.reader.sharedui.resources.manga_read_again
import app.honmani.reader.ui.MessageHost
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.honmani.reader.data.manga.MangaChapter
import app.honmani.reader.data.manga.MangaChapterFilter
import app.honmani.reader.data.manga.MangaOcrJobState
import app.honmani.reader.data.manga.MangaOcrJobStatus
import app.honmani.reader.data.manga.MangaReadStatus
import app.honmani.reader.data.manga.MangaReadingMode
import app.honmani.reader.data.manga.MangaSeries
import app.honmani.reader.data.manga.MangaSeriesSummary
import app.honmani.reader.data.manga.MangaShelf
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.LocalPlatformActions
import app.honmani.reader.sharedui.platform.PlatformBackHandler
import app.honmani.reader.sharedui.platform.fileSizeText
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_back
import app.honmani.reader.sharedui.resources.action_cancel
import app.honmani.reader.sharedui.resources.action_close_hidden
import app.honmani.reader.sharedui.resources.action_collapse
import app.honmani.reader.sharedui.resources.action_delete
import app.honmani.reader.sharedui.resources.action_dismiss
import app.honmani.reader.sharedui.resources.action_expand
import app.honmani.reader.sharedui.resources.action_sort
import app.honmani.reader.sharedui.resources.ic_bookmark
import app.honmani.reader.sharedui.resources.ic_bookmark_add
import app.honmani.reader.sharedui.resources.ic_bookmark_remove
import app.honmani.reader.sharedui.resources.ic_circle
import app.honmani.reader.sharedui.resources.ic_select_all
import app.honmani.reader.sharedui.resources.ic_sort
import app.honmani.reader.sharedui.resources.manga_about_less
import app.honmani.reader.sharedui.resources.manga_about_more
import app.honmani.reader.sharedui.resources.manga_bookmark
import app.honmani.reader.sharedui.resources.manga_bookmark_remove
import app.honmani.reader.sharedui.resources.manga_chapters_selected
import app.honmani.reader.sharedui.resources.manga_delete_failed
import app.honmani.reader.sharedui.resources.manga_delete_frees
import app.honmani.reader.sharedui.resources.manga_delete_in_folder
import app.honmani.reader.sharedui.resources.manga_delete_in_mihons
import app.honmani.reader.sharedui.resources.manga_delete_message
import app.honmani.reader.sharedui.resources.manga_delete_unread
import app.honmani.reader.sharedui.resources.manga_delete_unread_one
import app.honmani.reader.sharedui.resources.manga_delete_title
import app.honmani.reader.sharedui.resources.manga_downloaded_chapters
import app.honmani.reader.sharedui.resources.manga_filter_all
import app.honmani.reader.sharedui.resources.manga_filter_bookmarked
import app.honmani.reader.sharedui.resources.manga_first_first
import app.honmani.reader.sharedui.resources.manga_last_first
import app.honmani.reader.sharedui.resources.manga_mark_as
import app.honmani.reader.sharedui.resources.manga_mark_read
import app.honmani.reader.sharedui.resources.manga_mark_unread
import app.honmani.reader.sharedui.resources.manga_no_chapters_here
import app.honmani.reader.sharedui.resources.manga_none_bookmarked
import app.honmani.reader.sharedui.resources.manga_none_unread
import app.honmani.reader.sharedui.resources.manga_ocr_button
import app.honmani.reader.sharedui.resources.manga_ocr_failed
import app.honmani.reader.sharedui.resources.manga_ocr_open_failed
import app.honmani.reader.sharedui.resources.manga_ocr_page_progress
import app.honmani.reader.sharedui.resources.manga_ocr_pages
import app.honmani.reader.sharedui.resources.manga_ocr_some
import app.honmani.reader.sharedui.resources.manga_open_mihon
import app.honmani.reader.sharedui.resources.manga_open_mihon_failed
import app.honmani.reader.sharedui.resources.manga_page
import app.honmani.reader.sharedui.resources.manga_page_of
import app.honmani.reader.sharedui.resources.manga_read_and_downloaded
import app.honmani.reader.sharedui.resources.manga_read_up_to
import app.honmani.reader.sharedui.resources.manga_removed_chapters
import app.honmani.reader.sharedui.resources.manga_select
import app.honmani.reader.sharedui.resources.manga_select_all
import app.honmani.reader.sharedui.resources.manga_series_missing
import app.honmani.reader.sharedui.resources.manga_source_mokuro
import app.honmani.reader.sharedui.resources.manga_status_read
import app.honmani.reader.sharedui.resources.manga_status_read_again
import app.honmani.reader.sharedui.resources.manga_status_unread
import app.honmani.reader.ui.library.ActionTooltip
import app.honmani.reader.ui.mediumDateFormat
import app.honmani.reader.ui.onSecondaryClick
import app.honmani.reader.ui.settings.OcrModelsSettingsScreen
import app.honmani.reader.ui.theme.Haptic
import app.honmani.reader.ui.theme.LocalEInk
import app.honmani.reader.ui.theme.rememberHaptics
import java.io.File
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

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
    val container = LocalHonmaniContainer.current
    val actions = LocalPlatformActions.current
    val eInk = LocalEInk.current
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
    val newestFirst by container.mangaShelfSettings.newestFirst.collectAsState()
    var filter by rememberSaveable(seriesId) { mutableStateOf(MangaChapterFilter.ALL) }
    val listed = remember(downloadedChapters, filter, newestFirst) { MangaShelf.listed(downloadedChapters, filter, newestFirst) }
    // The chapters chosen to mark together, by their keys; from a long press on one.
    var selected by remember(seriesId) { mutableStateOf(emptySet<String>()) }
    var deleting by remember(seriesId) { mutableStateOf(false) }
    var failedToDelete by remember(seriesId) { mutableStateOf(0) }
    PlatformBackHandler(onBack = { if (selected.isNotEmpty()) selected = emptySet() else onBack() })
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

    val mihonFailed = stringResource(Res.string.manga_open_mihon_failed)
    val openFailed = stringResource(Res.string.manga_ocr_open_failed)
    val haptics = rememberHaptics()
    var showModels by rememberSaveable { mutableStateOf(false) }
    // Outlives the models page, so the way back leads to the same chapter.
    val chapterList = rememberLazyListState()
    // The card with its Continue button has scrolled away.
    val continueAway by remember { derivedStateOf { chapterList.firstVisibleItemIndex > 0 } }
    // Hands over to the page that downloads the models, and back here.
    if (showModels) {
        OcrModelsSettingsScreen(onBack = { showModels = false })
        return
    }

    fun toggle(chapter: MangaChapter) {
        haptics.perform(if (selected.isEmpty()) Haptic.LongPress else Haptic.Tick)
        selected = if (chapter.canonicalChapterKey in selected) selected - chapter.canonicalChapterKey else selected + chapter.canonicalChapterKey
    }

    /** A long press on a second chapter takes those in between as well, as in Mihon. */
    fun selectTo(chapter: MangaChapter) {
        haptics.perform(if (selected.isEmpty()) Haptic.LongPress else Haptic.Tick)
        selected = selectedUpTo(listed.map { it.canonicalChapterKey }, selected, chapter.canonicalChapterKey)
    }

    /** Does something with the chosen chapters, which ends the choosing. Writes the whole library file. */
    fun withSelected(keys: Collection<String> = selected, action: (Collection<String>) -> Unit) {
        val chosen = keys.toList()
        selected = emptySet()
        haptics.perform(Haptic.Confirm)
        container.applicationScope.launch(Dispatchers.IO) { action(chosen) }
    }

    if (deleting) {
        DeleteChaptersDialog(
            chapters = downloadedChapters.filter { it.canonicalChapterKey in selected },
            onDismiss = { deleting = false },
            onDelete = {
                deleting = false
                withSelected { keys -> failedToDelete = container.mangaChapterFiles.delete(seriesId, keys) }
            },
        )
    }
    if (failedToDelete > 0) {
        val message = pluralStringResource(Res.plurals.manga_delete_failed, failedToDelete, failedToDelete)
        LaunchedEffect(message) {
            snackbarHostState.showSnackbar(message, duration = SnackbarDuration.Long)
            failedToDelete = 0
        }
    }

    fun startOcr(chapter: MangaChapter) {
        if (!mangaOcrInstalled) {
            showModels = true
            return
        }
        scope.launch {
            if (!startChapterOcr(container, chapter, inAdvance = false)) snackbarHostState.showSnackbar(openFailed)
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { MessageHost(snackbarHostState) },
        floatingActionButton = {
            if (continueAway && selected.isEmpty() && continueChapter != null) {
                ExtendedFloatingActionButton(
                    text = { Text(stringResource(MangaViewerState.continueLabel(summary, continueChapter))) },
                    icon = { Icon(Icons.Filled.PlayArrow, contentDescription = null) },
                    onClick = { onOpenChapter(seriesId, continueChapter.canonicalChapterKey) },
                )
            }
        },
        bottomBar = {
            if (selected.isNotEmpty()) {
                ChapterActions(
                    onRead = { withSelected { store.markChapters(seriesId, it, MangaReadStatus.COMPLETED) } },
                    onReadUpTo = { withSelected(MangaShelf.upTo(downloadedChapters, selected)) { store.markChapters(seriesId, it, MangaReadStatus.COMPLETED) } },
                    onUnread = { withSelected { store.markChapters(seriesId, it, MangaReadStatus.UNREAD) } },
                )
            }
        },
        topBar = {
            if (selected.isNotEmpty()) {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = { selected = emptySet() }) {
                            Icon(Icons.Filled.Close, contentDescription = stringResource(Res.string.action_cancel))
                        }
                    },
                    title = { Text(pluralStringResource(Res.plurals.manga_chapters_selected, selected.size, selected.size)) },
                    actions = {
                        IconButton(onClick = { deleting = true }) {
                            Icon(Icons.Filled.Delete, contentDescription = stringResource(Res.string.action_delete))
                        }
                        val allBookmarked = downloadedChapters.filter { it.canonicalChapterKey in selected }.all { it.bookmarked }
                        IconButton(onClick = { withSelected { store.setBookmarked(seriesId, it, !allBookmarked) } }) {
                            Icon(
                                painterResource(if (allBookmarked) Res.drawable.ic_bookmark_remove else Res.drawable.ic_bookmark_add),
                                contentDescription = stringResource(if (allBookmarked) Res.string.manga_bookmark_remove else Res.string.manga_bookmark),
                            )
                        }
                        IconButton(onClick = { selected = listed.mapTo(HashSet()) { it.canonicalChapterKey } }) {
                            Icon(painterResource(Res.drawable.ic_select_all), contentDescription = stringResource(Res.string.manga_select_all))
                        }
                    },
                )
                return@Scaffold
            }
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(Res.string.action_back),
                        )
                    }
                },
                title = {
                    Text(
                        text = series?.title.orEmpty(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                actions = {
                    if (series != null) {
                        Box {
                            TextButton(onClick = { showModeMenu = true }) {
                                Text(stringResource(MangaViewerState.readingModeShortLabel(series.readingMode)))
                            }
                            DropdownMenu(
                                expanded = showModeMenu,
                                onDismissRequest = { showModeMenu = false },
                            ) {
                                for (mode in MangaReadingMode.entries) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(MangaViewerState.readingModeLabel(mode))) },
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
                                            // Writes the whole library file.
                                            container.applicationScope.launch(Dispatchers.IO) { store.setReadingMode(seriesId, mode) }
                                        },
                                    )
                                }
                                NewSeriesModeItem(series.readingMode) { showModeMenu = false }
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
                    Text(stringResource(Res.string.manga_series_missing), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(onClick = onBack) { Text(stringResource(Res.string.action_close_hidden)) }
                }
            }
            return@Scaffold
        }

        LazyColumn(
            state = chapterList,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = if (continueAway) 88.dp else 16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            item(key = "series-header") {
                MangaSeriesHeaderCard(
                    series = series,
                    summary = summary,
                    continueChapter = continueChapter,
                    firstChapter = downloadedChapters.firstOrNull(),
                    showOpenMihon = mihonInstalled && continueChapter == null,
                    dataDir = dataDir,
                    eInk = eInk,
                    onContinue = { ch -> onOpenChapter(seriesId, ch.canonicalChapterKey) },
                    onOpenMihon = {
                        if (!actions.openMihonApp()) {
                            scope.launch { snackbarHostState.showSnackbar(mihonFailed) }
                        }
                    },
                )
            }

            item(key = "tracking") { MangaTrackingLine(series) }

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
                                text = stringResource(Res.string.manga_ocr_failed),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = { container.mangaOcrScheduler.dismissFinished() }) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = stringResource(Res.string.action_dismiss),
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                )
                            }
                        }
                    }
                }
            }

            item(key = "downloaded-heading") {
                Text(
                    text = stringResource(Res.string.manga_downloaded_chapters, downloadedChapters.size),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
                if (downloadedChapters.size > 1) {
                    ChapterListOptions(filter, onFilter = { filter = it; selected = emptySet() }, newestFirst, container.mangaShelfSettings::setNewestFirst)
                }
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
                                text = stringResource(Res.string.manga_no_chapters_here),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            if (mihonInstalled) {
                                OutlinedButton(
                                    onClick = {
                                        if (!actions.openMihonApp()) {
                                            scope.launch {
                                                snackbarHostState.showSnackbar(mihonFailed)
                                            }
                                        }
                                    },
                                ) {
                                    Text(stringResource(Res.string.manga_open_mihon))
                                }
                            }
                        }
                    }
                }
            } else {
                if (listed.isEmpty()) {
                    item(key = "none-listed") {
                        Text(
                            stringResource(if (filter == MangaChapterFilter.BOOKMARKED) Res.string.manga_none_bookmarked else Res.string.manga_none_unread),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 16.dp),
                        )
                    }
                }
                items(
                    items = listed,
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
                        selected = chapter.canonicalChapterKey in selected,
                        choosing = selected.isNotEmpty(),
                        onOpen = { if (selected.isEmpty()) onOpenChapter(seriesId, chapter.canonicalChapterKey) else toggle(chapter) },
                        onSelect = { selectTo(chapter) },
                        onToggleRead = {
                            val next = if (chapter.status == MangaReadStatus.COMPLETED) {
                                MangaReadStatus.UNREAD
                            } else {
                                MangaReadStatus.COMPLETED
                            }
                            if (next == MangaReadStatus.COMPLETED) haptics.perform(Haptic.Confirm)
                            // Writes the whole library file.
                            container.applicationScope.launch(Dispatchers.IO) { store.markChapterStatus(seriesId, chapter.canonicalChapterKey, next) }
                        },
                        // A chapter read in advance gives way to the one asked for.
                        canStartOcr = ocrJob.status != MangaOcrJobStatus.RUNNING || ocrJob.inAdvance,
                        onStartOcr = { startOcr(chapter) },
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
                            text = stringResource(Res.string.manga_removed_chapters, removedChapters.size),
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
                            contentDescription = stringResource(if (showRemovedSection) Res.string.action_collapse else Res.string.action_expand),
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
                                if (next == MangaReadStatus.COMPLETED) haptics.perform(Haptic.Confirm)
                                // Writes the whole library file.
                                container.applicationScope.launch(Dispatchers.IO) { store.markChapterStatus(seriesId, chapter.canonicalChapterKey, next) }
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
    /** The first one on the device: where reading a finished series again starts. */
    firstChapter: MangaChapter?,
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
        Column {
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
                    series.author?.let { author ->
                        Text(author, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    series.sourceName?.takeIf { it.isNotBlank() }?.let { source -> SmallBadge(text = source) }
                    Text(
                        text = stringResource(Res.string.manga_read_and_downloaded, summary.readCount, summary.downloadedCount),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(2.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                                Text(stringResource(MangaViewerState.continueLabel(summary, continueChapter)))
                            }
                        } else if (firstChapter != null) {
                            Button(onClick = { onContinue(firstChapter) }, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)) {
                                Text(stringResource(Res.string.manga_read_again))
                            }
                        }
                        if (showOpenMihon) {
                            OutlinedButton(
                                onClick = onOpenMihon,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            ) {
                                Text(stringResource(Res.string.manga_open_mihon))
                            }
                        }
                    }
                }
            }
            series.description?.let { SeriesDescription(it) }
        }
    }
}

/** Three lines of what the series is about; a tap shows the rest. */
@Composable
private fun SeriesDescription(text: String) {
    var whole by rememberSaveable { mutableStateOf(false) }
    var cut by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (cut || whole) Modifier.clickable(role = Role.Button) { whole = !whole } else Modifier)
            .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = if (whole) Int.MAX_VALUE else 3,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { if (!whole) cut = it.hasVisualOverflow },
        )
        if (cut || whole) {
            Text(
                stringResource(if (whole) Res.string.manga_about_less else Res.string.manga_about_more),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 4.dp),
            )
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
    selected: Boolean,
    /** Chapters are being chosen: a tap chooses, and the buttons for one chapter are away. */
    choosing: Boolean,
    onOpen: () -> Unit,
    onSelect: () -> Unit,
    onToggleRead: () -> Unit,
    canStartOcr: Boolean,
    onStartOcr: () -> Unit,
    onCancelOcr: () -> Unit,
) {
    val isCompleted = chapter.status == MangaReadStatus.COMPLETED
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (eInk) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable(onLongClickLabel = stringResource(Res.string.manga_select), onLongClick = onSelect, onClick = onOpen)
            .onSecondaryClick(onSelect)
            .semantics { this.selected = selected },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                // The buttons' height, so the list stays put when they go away for choosing.
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = chapter.title,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (isCompleted) FontWeight.Normal else FontWeight.Medium,
                        color = if (isCompleted) {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (eInk) 1f else 0.65f)
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (chapter.bookmarked) {
                            Icon(
                                painterResource(Res.drawable.ic_bookmark),
                                contentDescription = stringResource(Res.string.manga_filter_bookmarked),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        Text(
                            text = formatChapterStatus(chapter),
                            style = MaterialTheme.typography.labelMedium,
                            color = when (chapter.status) {
                                MangaReadStatus.IN_PROGRESS -> MaterialTheme.colorScheme.primary
                                MangaReadStatus.COMPLETED -> if (chapter.readAgain) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                MangaReadStatus.UNREAD -> MaterialTheme.colorScheme.secondary
                            },
                        )
                        if (chapter.addedAt > 0L) {
                            Text(
                                text = chapterDate(chapter.addedAt),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (chapter.mokuroHandle != null) {
                            SmallBadge(text = stringResource(Res.string.manga_source_mokuro))
                        } else if (cachedPages > 0 && !isOcrRunningThis) {
                            val badge = if (chapter.pageCount > 0) {
                                stringResource(Res.string.manga_ocr_pages, cachedPages, chapter.pageCount)
                            } else {
                                stringResource(Res.string.manga_ocr_some)
                            }
                            SmallBadge(text = badge)
                        }
                    }
                }

                val fullyCached = chapter.pageCount > 0 && cachedPages >= chapter.pageCount
                // Not beside what was read: there it would only stand in the way of the titles.
                if (!choosing && !isCompleted && !isOcrRunningThis && chapter.mokuroHandle == null && !fullyCached) {
                    TextButton(onClick = onStartOcr, enabled = canStartOcr) { Text(stringResource(Res.string.manga_ocr_button)) }
                }
                if (!choosing) IconButton(onClick = onToggleRead) {
                    Icon(
                        painter = readMark(isCompleted),
                        contentDescription = stringResource(if (isCompleted) Res.string.manga_mark_unread else Res.string.manga_mark_read),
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
                    modifier = Modifier.fillMaxWidth().padding(end = 8.dp, bottom = 4.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        LinearProgressIndicator(
                            progress = { fraction },
                            modifier = Modifier.fillMaxWidth(),
                            drawStopIndicator = {},
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = stringResource(Res.string.manga_ocr_page_progress, ocrJob.completedPages, ocrJob.totalPages),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    OutlinedButton(
                        onClick = onCancelOcr,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text(stringResource(Res.string.action_cancel), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

/** Read, or the empty circle a tap fills: a tick there said it was read already. */
@Composable
private fun readMark(read: Boolean): Painter = if (read) rememberVectorPainter(Icons.Filled.CheckCircle) else painterResource(Res.drawable.ic_circle)

/** Which chapters are listed, and from which end. */
@Composable
private fun ChapterListOptions(filter: MangaChapterFilter, onFilter: (MangaChapterFilter) -> Unit, newestFirst: Boolean, onNewestFirst: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
        ) {
            for (choice in MangaChapterFilter.entries) {
                FilterChip(
                    selected = filter == choice,
                    onClick = { onFilter(choice) },
                    label = {
                        Text(
                            stringResource(
                                when (choice) {
                                    MangaChapterFilter.ALL -> Res.string.manga_filter_all
                                    MangaChapterFilter.UNREAD -> Res.string.manga_status_unread
                                    MangaChapterFilter.BOOKMARKED -> Res.string.manga_filter_bookmarked
                                },
                            ),
                        )
                    },
                )
            }
        }
        var ordering by remember { mutableStateOf(false) }
        Box {
            ActionTooltip(stringResource(Res.string.action_sort)) {
                IconButton(onClick = { ordering = true }) {
                    Icon(painterResource(Res.drawable.ic_sort), contentDescription = stringResource(Res.string.action_sort))
                }
            }
            DropdownMenu(expanded = ordering, onDismissRequest = { ordering = false }) {
                for (newest in listOf(false, true)) {
                    DropdownMenuItem(
                        text = { Text(stringResource(if (newest) Res.string.manga_last_first else Res.string.manga_first_first)) },
                        leadingIcon = { if (newest == newestFirst) Icon(Icons.Filled.Check, contentDescription = null) else Spacer(Modifier.size(24.dp)) },
                        onClick = {
                            ordering = false
                            onNewestFirst(newest)
                        },
                        modifier = Modifier.semantics { this.selected = newest == newestFirst },
                    )
                }
            }
        }
    }
}

/** What can be done with the chosen chapters, by name. */
@Composable
private fun ChapterActions(onRead: () -> Unit, onReadUpTo: () -> Unit, onUnread: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        FlowRow(
            horizontalArrangement = Arrangement.SpaceEvenly,
            itemVerticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
            Text(stringResource(Res.string.manga_mark_as), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = onRead) { Text(stringResource(Res.string.manga_status_read)) }
            TextButton(onClick = onReadUpTo) { Text(stringResource(Res.string.manga_read_up_to)) }
            TextButton(onClick = onUnread) { Text(stringResource(Res.string.manga_status_unread)) }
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
                painter = readMark(chapter.status == MangaReadStatus.COMPLETED),
                contentDescription = stringResource(
                    if (chapter.status == MangaReadStatus.COMPLETED) Res.string.manga_mark_unread else Res.string.manga_mark_read,
                ),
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

/** When a chapter's file came to this device. */
@Composable
private fun chapterDate(at: Long): String =
    remember(at) { Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate().format(mediumDateFormat()) }

@Composable
internal fun formatChapterStatus(chapter: MangaChapter): String = when (chapter.status) {
    MangaReadStatus.UNREAD -> stringResource(Res.string.manga_status_unread)
    MangaReadStatus.IN_PROGRESS -> {
        val current = chapter.lastPage + 1
        if (chapter.pageCount > 0) {
            stringResource(Res.string.manga_page_of, current, chapter.pageCount)
        } else {
            stringResource(Res.string.manga_page, current)
        }
    }
    MangaReadStatus.COMPLETED ->
        if (chapter.readAgain) stringResource(Res.string.manga_status_read_again, chapter.lastPage + 1, chapter.pageCount) else stringResource(Res.string.manga_status_read)
}

/** [selected] with [key] and all of [listed] between it and the nearest one selected; without [key] if it was selected. */
internal fun selectedUpTo(listed: List<String>, selected: Set<String>, key: String): Set<String> {
    if (key in selected) return selected - key
    val at = listed.indexOf(key)
    val nearest = listed.indices.filter { listed[it] in selected }.minByOrNull { kotlin.math.abs(it - at) }
    if (at < 0 || nearest == null) return selected + key
    return selected + listed.subList(minOf(at, nearest), maxOf(at, nearest) + 1)
}

/** In a menu of reading directions: whether manga added from now on begin with this one, [mode], too. Not said where nothing would change. */
@Composable
internal fun NewSeriesModeItem(mode: MangaReadingMode, onDone: () -> Unit) {
    val settings = LocalHonmaniContainer.current.mangaShelfSettings
    val standard by settings.newSeriesMode.collectAsStateWithLifecycle()
    if (mode == standard && mode == MangaReadingMode.RTL_PAGED) return
    HorizontalDivider()
    DropdownMenuItem(
        text = { Text(stringResource(Res.string.manga_mode_for_new)) },
        trailingIcon = if (mode == standard) ({ Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }) else null,
        modifier = Modifier.semantics { selected = mode == standard },
        onClick = {
            onDone()
            settings.setNewSeriesMode(if (mode == standard) MangaReadingMode.RTL_PAGED else mode)
        },
    )
}

/** Asks before the files of [chapters] go: how much room that makes, whose folder they are in and what is not read yet. */
@Composable
private fun DeleteChaptersDialog(chapters: List<MangaChapter>, onDismiss: () -> Unit, onDelete: () -> Unit) {
    val container = LocalHonmaniContainer.current
    val size by produceState(0L, chapters) {
        value = withContext(Dispatchers.IO) {
            chapters.groupBy { it.seriesId }.entries.sumOf { (series, own) -> container.mangaChapterFiles.size(series, own.map { it.canonicalChapterKey }) }
        }
    }
    val where = remember(chapters) {
        val folders = container.mangaLibraryStore.watchedFolders().associateBy { it.id }
        val theirs = chapters.filterNot { it.isOwnFile }.mapNotNull { folders[it.watchedFolderId] }
        when {
            theirs.any { MangaShelf.isMihons(it, container.mangaFolders.backups.value[it.id] ?: 0L) } -> Res.string.manga_delete_in_mihons
            chapters.any { !it.isOwnFile } -> Res.string.manga_delete_in_folder
            else -> null
        }
    }
    val unread = chapters.count { it.status != MangaReadStatus.COMPLETED }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(pluralStringResource(Res.plurals.manga_delete_title, chapters.size, chapters.size)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (unread > 0) {
                    Text(
                        if (chapters.size == 1) stringResource(Res.string.manga_delete_unread_one) else pluralStringResource(Res.plurals.manga_delete_unread, unread, unread),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                where?.let { Text(stringResource(it)) }
                if (size > 0L) Text(stringResource(Res.string.manga_delete_frees, fileSizeText(size)))
                Text(stringResource(Res.string.manga_delete_message))
            }
        },
        confirmButton = { TextButton(onClick = onDelete) { Text(stringResource(Res.string.action_delete)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_cancel)) } },
    )
}
