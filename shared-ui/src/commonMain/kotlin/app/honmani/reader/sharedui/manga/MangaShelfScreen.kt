/*
 * Copyright (C) 2026 CNFSD Labs
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package app.honmani.reader.sharedui.manga

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.honmani.reader.data.manga.MangaLibraryStore
import app.honmani.reader.data.manga.MangaSeries
import app.honmani.reader.data.manga.MangaSeriesStatus
import app.honmani.reader.data.manga.MangaShelf
import app.honmani.reader.data.manga.MangaShelfEntry
import app.honmani.reader.data.manga.MangaSort
import app.honmani.reader.data.opds.OpdsCatalog
import app.honmani.reader.platform.HonmaniLog
import app.honmani.reader.sharedui.platform.LayoutMode
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.LocalLayoutMode
import app.honmani.reader.sharedui.platform.LocalPlatformActions
import app.honmani.reader.sharedui.platform.PickedPlatformFile
import app.honmani.reader.sharedui.platform.PlatformBackHandler
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_close
import app.honmani.reader.sharedui.resources.action_dismiss
import app.honmani.reader.sharedui.resources.action_search
import app.honmani.reader.sharedui.resources.ic_history
import app.honmani.reader.sharedui.resources.library_continue_reading
import app.honmani.reader.sharedui.resources.library_filter_finished
import app.honmani.reader.sharedui.resources.library_selection_details
import app.honmani.reader.sharedui.resources.manga_add
import app.honmani.reader.sharedui.resources.manga_add_folder
import app.honmani.reader.sharedui.resources.manga_add_folder_details
import app.honmani.reader.sharedui.resources.manga_ahead_accept
import app.honmani.reader.sharedui.resources.manga_ahead_always
import app.honmani.reader.sharedui.resources.manga_ahead_begun
import app.honmani.reader.sharedui.resources.manga_ahead_read
import app.honmani.reader.sharedui.resources.manga_ahead_title
import app.honmani.reader.sharedui.resources.manga_backup_hint
import app.honmani.reader.sharedui.resources.manga_chapters
import app.honmani.reader.sharedui.resources.manga_empty_folders_message
import app.honmani.reader.sharedui.resources.manga_empty_message
import app.honmani.reader.sharedui.resources.manga_empty_no_dictionary
import app.honmani.reader.sharedui.resources.manga_empty_title
import app.honmani.reader.sharedui.resources.manga_fetching
import app.honmani.reader.sharedui.resources.manga_folder_choose
import app.honmani.reader.sharedui.resources.manga_history
import app.honmani.reader.sharedui.resources.manga_import_failed
import app.honmani.reader.sharedui.resources.manga_import_file
import app.honmani.reader.sharedui.resources.manga_imported
import app.honmani.reader.sharedui.resources.manga_importing
import app.honmani.reader.sharedui.resources.manga_new_chapters
import app.honmani.reader.sharedui.resources.manga_none_here
import app.honmani.reader.sharedui.resources.manga_not_on_device
import app.honmani.reader.sharedui.resources.manga_not_on_device_title
import app.honmani.reader.sharedui.resources.manga_open_mihon_failed
import app.honmani.reader.sharedui.resources.manga_own_server
import app.honmani.reader.sharedui.resources.manga_read_count
import app.honmani.reader.sharedui.resources.manga_refresh
import app.honmani.reader.sharedui.resources.manga_scanning
import app.honmani.reader.sharedui.resources.manga_search_hint
import app.honmani.reader.sharedui.resources.manga_search_mihon
import app.honmani.reader.sharedui.resources.manga_show_all
import app.honmani.reader.sharedui.resources.manga_sort_added
import app.honmani.reader.sharedui.resources.manga_sort_new_chapters
import app.honmani.reader.sharedui.resources.manga_sort_recent
import app.honmani.reader.sharedui.resources.manga_sort_unread
import app.honmani.reader.sharedui.resources.sort_easiest
import app.honmani.reader.sharedui.resources.sort_hardest
import app.honmani.reader.sharedui.resources.sort_title
import app.honmani.reader.ui.DifficultyBadge
import app.honmani.reader.ui.MangaArt
import app.honmani.reader.ui.SwipeableSnackbarHost
import app.honmani.reader.ui.library.ABOVE_TOOLBAR
import app.honmani.reader.ui.library.ActionTooltip
import app.honmani.reader.ui.library.BookTitle
import app.honmani.reader.ui.library.ContinueBubble
import app.honmani.reader.ui.library.CoverColumns
import app.honmani.reader.ui.library.CoverProgress
import app.honmani.reader.ui.library.FinishedLink
import app.honmani.reader.ui.library.ListColumns
import app.honmani.reader.ui.library.PlaceholderCover
import app.honmani.reader.ui.library.ReadingStatus
import app.honmani.reader.ui.library.ShelfRow
import app.honmani.reader.ui.library.SortMenuButton
import app.honmani.reader.ui.library.StatusFilters
import app.honmani.reader.ui.library.ToolbarSearchField
import app.honmani.reader.ui.library.rememberCover
import app.honmani.reader.ui.library.rememberTuckAway
import app.honmani.reader.ui.library.tucksAway
import app.honmani.reader.ui.onSecondaryClick
import app.honmani.reader.ui.shownWhilePointed
import app.honmani.reader.ui.theme.LocalEInk
import app.honmani.reader.ui.theme.LocalMotionEnabled
import app.honmani.reader.ui.theme.MotionLinearProgress
import app.honmani.reader.ui.theme.motionEffects
import app.honmani.reader.ui.theme.motionSpatial
import app.honmani.reader.ui.theme.pressScale
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private const val SHELF_TAG = "Honmani.manga.shelf"

/** The library's manga side: laid out as the books are, with everything in reach of the thumb. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MangaShelfScreen(
    onOpenSeries: (String) -> Unit,
    onOpenChapter: (seriesId: String, chapterKey: String) -> Unit,
    /** Opens the page the recognition models are downloaded on. */
    onOpenModels: () -> Unit,
    /** The reader's own servers. */
    servers: List<OpdsCatalog>,
    onOpenServer: (OpdsCatalog) -> Unit,
    onEditServer: (OpdsCatalog) -> Unit,
    onAddServer: () -> Unit,
    /** Whether the search is open: the tabs below make room for the keyboard. */
    onSearching: (Boolean) -> Unit,
    /** Of both pages of the library; [showMessages]: this one is in view. */
    messages: SnackbarHostState,
    /** Lives on while the other page is shown: an import tells how it ended there too. */
    libraryScope: CoroutineScope,
    showMessages: Boolean,
    modifier: Modifier = Modifier,
) {
    val container = LocalHonmaniContainer.current
    val actions = LocalPlatformActions.current
    val motion = LocalMotionEnabled.current
    val scope = rememberCoroutineScope()
    val store = container.mangaLibraryStore
    val settings = container.mangaShelfSettings
    val folders = container.mangaFolders
    val dataDir = remember(store) { store.storeFile.parentFile ?: File(".") }

    val library by store.state.collectAsStateWithLifecycle()
    val sort by settings.sort.collectAsStateWithLifecycle()
    val readAhead by settings.readAhead.collectAsStateWithLifecycle()
    val dismissedContinue by settings.dismissedContinue.collectAsStateWithLifecycle()
    val hintDismissed by settings.backupHintDismissed.collectAsStateWithLifecycle()
    val following by remember { container.mangaServers.followed.map { it.isNotEmpty() } }.collectAsStateWithLifecycle(false)
    val fetching by container.mangaServers.fetching.collectAsStateWithLifecycle()
    val scanning by folders.scanning.collectAsStateWithLifecycle()
    val backups by folders.backups.collectAsStateWithLifecycle()
    val ahead by folders.ahead.collectAsStateWithLifecycle()
    val modelsInstalled by container.mangaOcrModelStore.isInstalled.collectAsStateWithLifecycle()
    val grades by container.mangaDifficultyStore.grades.collectAsStateWithLifecycle()
    val showDifficulty by container.appearanceSettings.showDifficulty.collectAsStateWithLifecycle()

    var filter by rememberSaveable { mutableStateOf<ReadingStatus?>(null) }
    var category by rememberSaveable { mutableStateOf<String?>(null) }
    var history by rememberSaveable { mutableStateOf(false) }
    val asList by container.appearanceSettings.shelfAsList.collectAsStateWithLifecycle()
    val hideFinished by container.appearanceSettings.hideFinished.collectAsStateWithLifecycle()
    var gone by rememberSaveable { mutableStateOf(false) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var adding by rememberSaveable { mutableStateOf(false) }
    var detailsFor by rememberSaveable { mutableStateOf<String?>(null) }
    var importing by remember { mutableStateOf<String?>(null) }
    val gridState = rememberLazyGridState()
    val addFolder = rememberMangaFolderAdder()

    val skill by remember { container.skillTracker.estimate.map { it.current }.distinctUntilChanged() }.collectAsStateWithLifecycle(null)
    fun difficulty(seriesId: String): Int? = grades[seriesId]?.difficulty?.score?.takeIf { it > 0 }
    val entries = remember(library) { MangaShelf.entries(library) }
    val onDevice = remember(entries) { entries.filter { it.onDevice } }
    val goneCount = entries.size - onDevice.size
    val categories = remember(onDevice) { MangaShelf.categories(onDevice) }
    val hasHistory = remember(library) { MangaShelf.history(library).isNotEmpty() }
    // Renamed or taken away, also by another device.
    LaunchedEffect(categories) { if (category !in categories) category = null }
    val within = category?.takeIf { !gone && query.isBlank() }
    // As on the book shelf: a search looks at every series.
    val leaveOut = hideFinished && !gone && filter == null && query.isBlank()
    fun inCategory(entry: MangaShelfEntry) = within == null || within in entry.series.categories.orEmpty()
    val finishedLeftOut = if (leaveOut) onDevice.count { it.status == MangaSeriesStatus.FINISHED && inCategory(it) } else 0
    val shown = remember(entries, grades, sort, filter, gone, query, leaveOut, within) {
        val shelf = if (gone) entries.filter { !it.onDevice } else onDevice
        MangaShelf.sorted(shelf, sort, ::difficulty)
            .filter { inCategory(it) && (filter == null || it.status.reading() == filter) && !(leaveOut && it.status == MangaSeriesStatus.FINISHED) && MangaShelf.matches(it.series, query) }
    }

    LaunchedEffect(folders) { folders.scanOnce() }
    LaunchedEffect(container) {
        container.mangaServers.arrived.collect { messages.showSnackbar(getPluralString(Res.plurals.manga_new_chapters, it, it)) }
    }
    // Also after the models were downloaded, and to grade what was read meanwhile.
    LaunchedEffect(modelsInstalled) { container.mangaReadAhead.wake() }
    // The last one gone has come back: its page would be empty.
    LaunchedEffect(goneCount) { if (goneCount == 0) gone = false }
    // A new order or filter starts at the top; coming back to this page keeps the place.
    var shownOrder by rememberSaveable { mutableStateOf(listOf(sort, filter, gone, category).joinToString()) }
    LaunchedEffect(sort, filter, gone, category) {
        val order = listOf(sort, filter, gone, category).joinToString()
        if (order != shownOrder) {
            gridState.scrollToItem(0)
            shownOrder = order
        }
    }

    fun refresh() {
        folders.scan()
        container.mangaServers.check(asked = true)
    }

    fun openGone() {
        // The filter chips are not shown there.
        filter = null
        gone = true
    }

    fun endSearch() {
        searching = false
        query = ""
    }
    PlatformBackHandler(enabled = gone && !searching) { gone = false }
    PlatformBackHandler(enabled = searching) { endSearch() }
    LaunchedEffect(searching) { onSearching(searching) }

    fun importFile() {
        if (importing != null) return
        libraryScope.launch {
            val picked = actions.pickBookFile(listOf("cbz", "zip", "pdf")) ?: return@launch
            importing = picked.name
            val message = try {
                getString(Res.string.manga_imported, withContext(Dispatchers.IO) { importStandalone(container.mangaLibraryStore, dataDir, picked) })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                HonmaniLog.w(SHELF_TAG, "Standalone CBZ import failed", e)
                getString(Res.string.manga_import_failed)
            } finally {
                importing = null
            }
            messages.showSnackbar(message)
        }
    }

    // The series read last that has a chapter waiting.
    val next = remember(library) {
        val entry = MangaShelf.sorted(onDevice.filter { it.status == MangaSeriesStatus.READING && it.unread > 0 }, MangaSort.RECENT).firstOrNull()
        entry?.let { store.nextChapterToContinue(it.series.seriesId)?.let { chapter -> it to chapter } }
    }?.takeIf { (entry, chapter) -> dismissedContinue != "${entry.series.seriesId}/${chapter.canonicalChapterKey}" }

    // What is not on the shelf may be found in Mihon, whose downloads appear here by themselves.
    val mihon = remember(actions, searching) { searching && actions.isMihonInstalled() }
    val inMihon: (@Composable () -> Unit)? = if (mihon && query.isNotBlank()) {
        {
            TextButton(
                onClick = {
                    if (!actions.searchInMihon(query)) libraryScope.launch { messages.showSnackbar(getString(Res.string.manga_open_mihon_failed)) }
                },
            ) {
                Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(stringResource(Res.string.manga_search_mihon, query.trim()), modifier = Modifier.padding(start = 8.dp))
            }
        }
    } else {
        null
    }

    // The bubble makes room while the reader looks through the shelf.
    val tuck = rememberTuckAway(with(LocalDensity.current) { 24.dp.toPx() })
    LaunchedEffect(onDevice, next?.first?.series?.seriesId) { tuck.show() }

    // As in the library: on top in a wide window.
    val onTop = LocalLayoutMode.current == LayoutMode.Expanded
    val toolbar: @Composable () -> Unit = {
        if (searching) {
            ToolbarSearchField(query, stringResource(Res.string.manga_search_hint), onSearch = { query = it }, onEndSearch = ::endSearch)
        } else if (entries.isNotEmpty()) {
            if (categories.isNotEmpty() && !gone) {
                CategoryRow(
                    categories, category, onChoose = { category = it },
                    // Writes the whole library file.
                    onRename = { from, to ->
                        if (category == from) category = to.ifBlank { null }
                        container.applicationScope.launch(Dispatchers.IO) { store.renameCategory(from, to) }
                    },
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Box(modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState())) {
                    if (gone) {
                        FilterChip(
                            selected = true,
                            onClick = { gone = false },
                            label = { Text(stringResource(Res.string.manga_not_on_device_title)) },
                            trailingIcon = { Icon(Icons.Filled.Close, contentDescription = stringResource(Res.string.action_close), modifier = Modifier.size(18.dp)) },
                        )
                    } else {
                        val counts = remember(onDevice, within) { onDevice.filter(::inCategory).groupingBy { it.status.reading() }.eachCount() }
                        StatusFilters(filter, counts) { filter = it }
                    }
                }
                SortMenuButton(
                    entries = MangaSort.entries,
                    chosen = sort,
                    changed = sort != MangaSort.RECENT,
                    label = { sortName(it) },
                    onSort = settings::setSort,
                    hideFinished = hideFinished,
                    onHideFinished = container.appearanceSettings::setHideFinished,
                    asList = asList,
                    onAsList = container.appearanceSettings::setShelfAsList,
                )
                if (hasHistory) {
                    ActionTooltip(stringResource(Res.string.manga_history)) {
                        FilledTonalIconButton(onClick = { history = true }) {
                            Icon(painterResource(Res.drawable.ic_history), contentDescription = stringResource(Res.string.manga_history))
                        }
                    }
                }
                ActionTooltip(stringResource(Res.string.action_search)) {
                    FilledTonalIconButton(
                        onClick = {
                            searching = true
                            filter = null
                        },
                    ) { Icon(Icons.Filled.Search, contentDescription = stringResource(Res.string.action_search)) }
                }
                ActionTooltip(stringResource(Res.string.manga_add)) {
                    FilledTonalIconButton(onClick = { adding = true }) {
                        Icon(Icons.Filled.Add, contentDescription = stringResource(Res.string.manga_add))
                    }
                }
            }
        }
    }
    Scaffold(
        modifier = modifier.nestedScroll(tuck),
        topBar = { if (onTop) toolbar() },
        bottomBar = {
            // While searching the tabs are gone, so the field keeps clear of the system's own bar.
            Column(modifier = Modifier.imePadding().then(if (searching) Modifier.navigationBarsPadding() else Modifier)) {
                val fade = MaterialTheme.colorScheme.background
                Column(
                    modifier = if (LocalEInk.current) {
                        Modifier.background(fade)
                    } else {
                        Modifier.background(Brush.verticalGradient(0f to fade.copy(alpha = 0f), 0.55f to fade.copy(alpha = 0.85f), 1f to fade))
                    },
                ) {
                    val lastNext = remember { arrayOf(next) }
                    if (next != null) lastNext[0] = next
                    AnimatedVisibility(
                        visible = next != null && !searching,
                        enter = if (motion) fadeIn(motionEffects()) + expandVertically(motionSpatial()) else EnterTransition.None,
                        exit = if (motion) fadeOut(motionEffects()) + shrinkVertically(motionSpatial()) else ExitTransition.None,
                        modifier = Modifier.tucksAway(tuck.tucked),
                    ) {
                        lastNext[0]?.let { (entry, chapter) ->
                            val series = entry.series
                            ContinueBubble(
                                cover = { MangaCover(series, dataDir, corner = 4) },
                                label = stringResource(Res.string.library_continue_reading),
                                title = series.title,
                                detail = chapter.title,
                                onOpen = { onOpenChapter(series.seriesId, chapter.canonicalChapterKey) },
                                onDismiss = { settings.dismissContinue("${series.seriesId}/${chapter.canonicalChapterKey}") },
                            )
                        }
                    }
                    if (!onTop) toolbar()
                }
            }
        },
        snackbarHost = { if (showMessages) SwipeableSnackbarHost(messages, Modifier.padding(bottom = ABOVE_TOOLBAR)) },
    ) { padding ->
        val bottomInset = padding.calculateBottomPadding()
        Column(modifier = Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
            val busy = importing?.let { stringResource(Res.string.manga_importing, it) }
                ?: fetching?.let { stringResource(Res.string.manga_fetching, it) }
                ?: if (scanning) stringResource(Res.string.manga_scanning) else null
            if (busy != null) {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                    Text(busy, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (motion) MotionLinearProgress(modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
                }
            }
            val stillAhead = remember(ahead, library) { ahead?.diff?.remaining(library) }
            val aheadRead = stillAhead?.readCount ?: 0
            val aheadBegun = stillAhead?.begunCount ?: 0
            if (aheadRead + aheadBegun > 0) {
                Notice(
                    title = stringResource(Res.string.manga_ahead_title),
                    message = listOfNotNull(
                        aheadRead.takeIf { it > 0 }?.let { pluralStringResource(Res.plurals.manga_ahead_read, it, it) },
                        aheadBegun.takeIf { it > 0 }?.let { pluralStringResource(Res.plurals.manga_ahead_begun, it, it) },
                    ).joinToString(" "),
                    action = stringResource(Res.string.manga_ahead_accept),
                    onAction = folders::acceptAhead,
                    onDismiss = folders::skipAhead,
                    second = stringResource(Res.string.manga_ahead_always),
                    onSecond = {
                        container.tachibkSync.setAutoApply(true)
                        folders.acceptAhead()
                    },
                )
            }
            if (!hintDismissed && actions.isMihonInstalled() && library.watchedFolders.isNotEmpty() && library.watchedFolders.all(MangaShelf::hidesMihonBackups)) {
                Notice(
                    title = null,
                    message = stringResource(Res.string.manga_backup_hint),
                    action = stringResource(Res.string.manga_folder_choose),
                    onAction = addFolder,
                    onDismiss = settings::dismissBackupHint,
                )
            }
            PullToRefreshBox(
                // The line above says so already, and for longer than a pull should stay open.
                isRefreshing = false,
                onRefresh = ::refresh,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) {
                when {
                    entries.isEmpty() -> EmptyShelf(
                        hasFolders = library.watchedFolders.isNotEmpty(),
                        onAddFolder = addFolder,
                        onImport = ::importFile,
                        // One there already is opened from the plus, like everything else.
                        onServer = { if (servers.isEmpty()) onAddServer() else adding = true },
                        onRefresh = ::refresh,
                        onMore = { adding = true },
                        modifier = Modifier.padding(bottom = bottomInset),
                    )
                    shown.isEmpty() -> Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = bottomInset),
                    ) {
                        Text(stringResource(Res.string.manga_none_here), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        inMihon?.invoke()
                        if (filter != null || query.isNotEmpty() || within != null) {
                            OutlinedButton(
                                onClick = {
                                    filter = null
                                    category = null
                                    endSearch()
                                },
                            ) { Text(stringResource(Res.string.manga_show_all)) }
                        }
                        if (finishedLeftOut > 0) FinishedLink(finishedLeftOut) { filter = ReadingStatus.FINISHED }
                        if (goneCount > 0 && !gone) GoneLink(goneCount) { openGone() }
                    }
                    else -> LazyVerticalGrid(
                        columns = if (asList) ListColumns else CoverColumns,
                        state = gridState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = bottomInset + 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(if (asList) 4.dp else 16.dp),
                    ) {
                        items(shown, key = { it.series.seriesId }) { entry ->
                            MangaCard(
                                entry = entry,
                                dataDir = dataDir,
                                difficulty = if (showDifficulty) difficulty(entry.series.seriesId) else null,
                                skill = skill,
                                // As with books: a tap reads on. With everything read, the chapters to choose from.
                                onOpen = {
                                    val id = entry.series.seriesId
                                    val next = store.nextChapterToContinue(id)
                                    if (next != null) onOpenChapter(id, next.canonicalChapterKey) else onOpenSeries(id)
                                },
                                onDetails = { detailsFor = entry.series.seriesId },
                                onChapters = { onOpenSeries(entry.series.seriesId) },
                                modifier = if (motion) Modifier.animateItem() else Modifier,
                                asList = asList,
                            )
                        }
                        if (finishedLeftOut > 0) {
                            item(key = "finished", span = { GridItemSpan(maxLineSpan) }) {
                                FinishedLink(finishedLeftOut) { filter = ReadingStatus.FINISHED }
                            }
                        }
                        if (inMihon != null) {
                            item(key = "mihon", span = { GridItemSpan(maxLineSpan) }) { inMihon() }
                        }
                        if (goneCount > 0 && !gone && !searching) {
                            item(key = "gone", span = { GridItemSpan(maxLineSpan) }) { GoneLink(goneCount) { openGone() } }
                        }
                    }
                }
            }
        }
    }

    if (history) {
        MangaHistorySheet(
            library, dataDir,
            onOpen = {
                history = false
                onOpenChapter(it.series.seriesId, it.chapter.canonicalChapterKey)
            },
            onDismiss = { history = false },
        )
    }

    if (adding) {
        AddMangaSheet(
            folders = library.watchedFolders,
            backups = backups,
            readAhead = readAhead,
            onReadAhead = {
                container.setMangaReadAhead(it)
                if (it && !modelsInstalled) {
                    adding = false
                    onOpenModels()
                }
            },
            onAddFolder = {
                adding = false
                addFolder()
            },
            onImportFile = {
                adding = false
                importFile()
            },
            servers = servers,
            onOpenServer = {
                adding = false
                onOpenServer(it)
            },
            onEditServer = {
                adding = false
                onEditServer(it)
            },
            onAddServer = {
                adding = false
                onAddServer()
            },
            onRefresh = {
                adding = false
                refresh()
            }.takeIf { library.watchedFolders.isNotEmpty() || following },
            onRemoveFolder = folders::remove,
            onDismiss = { adding = false },
        )
    }

    detailsFor?.let { id -> entries.firstOrNull { it.series.seriesId == id } }?.let { entry ->
        MangaSeriesSheet(
            entry = entry,
            categories = categories,
            grade = grades[entry.series.seriesId],
            dataDir = dataDir,
            onContinue = store.nextChapterToContinue(entry.series.seriesId)?.let { chapter ->
                {
                    detailsFor = null
                    onOpenChapter(entry.series.seriesId, chapter.canonicalChapterKey)
                }
            },
            onChapters = {
                detailsFor = null
                onOpenSeries(entry.series.seriesId)
            },
            onDismiss = { detailsFor = null },
        )
    }
}

/** The same three states as a book's, for the same filters and icons. */
internal fun MangaSeriesStatus.reading(): ReadingStatus = when (this) {
    MangaSeriesStatus.NOT_STARTED -> ReadingStatus.NOT_STARTED
    MangaSeriesStatus.READING -> ReadingStatus.READING
    MangaSeriesStatus.FINISHED -> ReadingStatus.FINISHED
}

@Composable
private fun sortName(sort: MangaSort): String = stringResource(
    when (sort) {
        MangaSort.RECENT -> Res.string.manga_sort_recent
        MangaSort.NEW_CHAPTERS -> Res.string.manga_sort_new_chapters
        MangaSort.ADDED -> Res.string.manga_sort_added
        MangaSort.UNREAD -> Res.string.manga_sort_unread
        MangaSort.EASIEST -> Res.string.sort_easiest
        MangaSort.HARDEST -> Res.string.sort_hardest
        MangaSort.TITLE -> Res.string.sort_title
    },
)

/** Copies a picked file into the app and returns its series' title. */
private fun importStandalone(store: MangaLibraryStore, dataDir: File, picked: PickedPlatformFile): String {
    val chapter = (picked.openStream() ?: picked.localFile?.inputStream())?.use { importMangaFile(store, dataDir, it, picked.name) }
        ?: error("Could not read the picked file")
    return store.seriesById(chapter.seriesId)?.title ?: chapter.title
}

@Composable
private fun Notice(title: String?, message: String, action: String, onAction: () -> Unit, onDismiss: () -> Unit, second: String? = null, onSecond: () -> Unit = {}) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
    ) {
        Column(modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(modifier = Modifier.weight(1f).padding(top = 10.dp)) {
                    title?.let { Text(it, style = MaterialTheme.typography.titleSmall) }
                    Text(message, style = MaterialTheme.typography.bodyMedium)
                }
                IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, contentDescription = stringResource(Res.string.action_dismiss)) }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                TextButton(onClick = onAction, contentPadding = PaddingValues(0.dp)) { Text(action) }
                if (second != null) TextButton(onClick = onSecond, contentPadding = PaddingValues(0.dp)) { Text(second) }
            }
        }
    }
}

@Composable
private fun GoneLink(count: Int, onShow: () -> Unit) {
    Surface(
        onClick = onShow,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 8.dp).fillMaxWidth(),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 48.dp).padding(horizontal = 16.dp)) {
            Text(pluralStringResource(Res.plurals.manga_not_on_device, count, count), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MangaCard(
    entry: MangaShelfEntry,
    dataDir: File,
    difficulty: Int?,
    skill: Int?,
    onOpen: () -> Unit,
    onDetails: () -> Unit,
    onChapters: () -> Unit,
    modifier: Modifier = Modifier,
    asList: Boolean = false,
) {
    if (asList) {
        ShelfRow(
            title = entry.series.title,
            detail = stringResource(Res.string.manga_read_count, entry.read, entry.known),
            progress = if (entry.read in 1..<entry.known) entry.read.toFloat() / entry.known else null,
            finished = entry.status == MangaSeriesStatus.FINISHED,
            difficulty = difficulty,
            skill = skill,
            onOpen = onOpen,
            onLongPress = onDetails,
            modifier = modifier,
            trailing = {
                IconButton(onClick = onChapters) {
                    Icon(
                        Icons.AutoMirrored.Filled.List,
                        contentDescription = stringResource(Res.string.manga_chapters),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
        ) { MangaCover(entry.series, dataDir, corner = 5) }
        return
    }
    val interactions = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .combinedClickable(
                interactionSource = interactions,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onOpen,
                onLongClickLabel = stringResource(Res.string.library_selection_details),
                onLongClick = onDetails,
            )
            .onSecondaryClick(onDetails),
    ) {
        Box(Modifier.pressScale(interactions)) {
            MangaCover(entry.series, dataDir, shadow = true)
            val inProgress = entry.read > 0 && entry.read < entry.known
            if (difficulty != null) {
                // In the same corner as on a book, above the progress bar.
                DifficultyBadge(
                    difficulty,
                    skill = skill,
                    modifier = Modifier.align(Alignment.BottomStart).padding(start = 5.dp, bottom = if (inProgress) 18.dp else 5.dp),
                )
            }
            if (inProgress) CoverProgress(entry.read.toFloat() / entry.known, Modifier.align(Alignment.BottomCenter))
            if (entry.status == MangaSeriesStatus.FINISHED) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = stringResource(Res.string.library_filter_finished),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).background(MaterialTheme.colorScheme.surface, CircleShape),
                )
            }
        }
        BookTitle(
            entry.series.title,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 2,
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
        )
        // The button beside the count: beside the title it took a quarter of its room.
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(Res.string.manga_read_count, entry.read, entry.known),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            // With a mouse nobody thinks of a long press.
            if (LocalPlatformActions.current.isDesktop) {
                IconButton(onClick = onDetails, modifier = Modifier.size(28.dp).shownWhilePointed(interactions)) {
                    Icon(Icons.Filled.MoreVert, contentDescription = stringResource(Res.string.library_selection_details))
                }
            } else {
                // A tap on the cover reads on; the way to the chapters must be seen, too.
                IconButton(onClick = onChapters, modifier = Modifier.size(32.dp)) {
                    Icon(
                        Icons.AutoMirrored.Filled.List,
                        contentDescription = stringResource(Res.string.manga_chapters),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

/** A series' cover in the shape of a book's. */
@Composable
internal fun MangaCover(series: MangaSeries, dataDir: File?, modifier: Modifier = Modifier, corner: Int = 10, shadow: Boolean = false) {
    val shape = RoundedCornerShape(corner.dp)
    val eInk = LocalEInk.current
    MangaCoverThumbnail(
        series = series,
        dataDir = dataDir,
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(2f / 3f)
            .then(if (shadow && !eInk) Modifier.shadow(3.dp, shape) else Modifier)
            .clip(shape)
            .then(if (eInk) Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape) else Modifier),
    )
}

@Composable
internal fun MangaCoverThumbnail(
    series: MangaSeries,
    dataDir: File?,
    modifier: Modifier = Modifier,
) {
    val file = remember(series.coverThumbPath, series.seriesId, dataDir) {
        mangaSeriesCover(series, dataDir)
    }
    val cover by rememberCover(file, remember(file) { file?.lastModified() ?: 0 })
    val bitmap = cover?.picture

    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = series.title,
            contentScale = ContentScale.Crop,
            modifier = modifier,
        )
    } else if (cover == null) {
        Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant))
    } else {
        PlaceholderCover(series.title, modifier)
    }
}

@Composable
private fun EmptyShelf(
    hasFolders: Boolean,
    onAddFolder: () -> Unit,
    onImport: () -> Unit,
    onServer: () -> Unit,
    onRefresh: () -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Without a dictionary a tapped word finds nothing: not promised then.
    val container = LocalHonmaniContainer.current
    val dictionaries by produceState<List<*>?>(null, container) { container.dictionaryRepository.dictionaries.collect { value = it } }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(32.dp),
    ) {
        MangaArt()
        Text(stringResource(Res.string.manga_empty_title), style = MaterialTheme.typography.titleLarge)
        Text(
            text = stringResource(
                when {
                    hasFolders -> Res.string.manga_empty_folders_message
                    dictionaries?.isEmpty() == true -> Res.string.manga_empty_no_dictionary
                    else -> Res.string.manga_empty_message
                },
            ),
            style = MaterialTheme.typography.bodyMedium.copy(lineBreak = LineBreak.Heading),
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (hasFolders) {
            Button(onClick = onRefresh) { Text(stringResource(Res.string.manga_refresh)) }
            TextButton(onClick = onMore) { Text(stringResource(Res.string.manga_add)) }
        } else {
            Button(onClick = onAddFolder) { Text(stringResource(Res.string.manga_add_folder)) }
            TextButton(onClick = onImport) { Text(stringResource(Res.string.manga_import_file)) }
            TextButton(onClick = onServer) { Text(stringResource(Res.string.manga_own_server)) }
            if (LocalPlatformActions.current.isMihonInstalled()) {
                Text(
                    text = stringResource(Res.string.manga_add_folder_details),
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
