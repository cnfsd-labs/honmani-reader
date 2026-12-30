package app.honmani.reader.ui.library

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.honmani.reader.audio.UiSound
import app.honmani.reader.data.dictionary.DictionaryCatalog
import app.honmani.reader.data.library.BookFormat
import app.honmani.reader.data.library.FolderResult
import app.honmani.reader.data.ocr.PdfOcrJobState
import app.honmani.reader.data.opds.AutoImportStatus
import app.honmani.reader.data.settings.CoverSize
import app.honmani.reader.data.settings.ShelfStacks
import app.honmani.reader.data.stats.Milestone
import app.honmani.reader.readaloud.AudiobookExportResult
import app.honmani.reader.sharedui.manga.MangaShelfScreen
import app.honmani.reader.sharedui.manga.rememberMangaFolderAdder
import app.honmani.reader.sharedui.ocr.PdfOcrConfirmSheet
import app.honmani.reader.sharedui.ocr.PdfOcrProgressCard
import app.honmani.reader.sharedui.platform.FileKind
import app.honmani.reader.sharedui.platform.LayoutMode
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.LocalLayoutMode
import app.honmani.reader.sharedui.platform.PlatformBackHandler
import app.honmani.reader.sharedui.platform.rememberClipboardText
import app.honmani.reader.sharedui.platform.rememberFilesPicker
import app.honmani.reader.sharedui.platform.rememberFolderPicker
import app.honmani.reader.sharedui.platform.rememberSavePicker
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_cancel
import app.honmani.reader.sharedui.resources.action_remove
import app.honmani.reader.sharedui.resources.action_reset
import app.honmani.reader.sharedui.resources.action_save
import app.honmani.reader.sharedui.resources.action_undo
import app.honmani.reader.sharedui.resources.action_view_progress
import app.honmani.reader.sharedui.resources.book_removed
import app.honmani.reader.sharedui.resources.books_removed
import app.honmani.reader.sharedui.resources.folder_create
import app.honmani.reader.sharedui.resources.folder_new_title
import app.honmani.reader.sharedui.resources.folder_rename
import app.honmani.reader.sharedui.resources.library_adding
import app.honmani.reader.sharedui.resources.library_auto_imported
import app.honmani.reader.sharedui.resources.library_auto_importing
import app.honmani.reader.sharedui.resources.library_dictionaries_failed
import app.honmani.reader.sharedui.resources.library_refreshing
import app.honmani.reader.sharedui.resources.library_shelf_books
import app.honmani.reader.sharedui.resources.library_shelf_manga
import app.honmani.reader.sharedui.resources.library_show_added
import app.honmani.reader.sharedui.resources.library_show_all
import app.honmani.reader.sharedui.resources.library_stack_books
import app.honmani.reader.sharedui.resources.manga_scan_done
import app.honmani.reader.sharedui.resources.manga_scan_failed
import app.honmani.reader.sharedui.resources.manga_scan_from_mihon
import app.honmani.reader.sharedui.resources.manga_scan_unreadable
import app.honmani.reader.sharedui.resources.milestone_reached
import app.honmani.reader.sharedui.resources.milestones_reached
import app.honmani.reader.sharedui.resources.onboarding_free_books
import app.honmani.reader.sharedui.resources.onboarding_retry
import app.honmani.reader.sharedui.resources.remove_book_message
import app.honmani.reader.sharedui.resources.remove_book_statistics
import app.honmani.reader.sharedui.resources.remove_book_title
import app.honmani.reader.sharedui.resources.remove_books_message
import app.honmani.reader.sharedui.resources.remove_books_statistics
import app.honmani.reader.sharedui.resources.remove_books_title
import app.honmani.reader.sharedui.resources.reset_progress_message
import app.honmani.reader.sharedui.resources.reset_progress_title
import app.honmani.reader.sharedui.resources.shared_text_title
import app.honmani.reader.sharedui.resources.words_search_clear
import app.honmani.reader.ui.PageTabRow
import app.honmani.reader.ui.SwipeableSnackbarHost
import app.honmani.reader.ui.aozora.AozoraScreen
import app.honmani.reader.ui.dictionaries.DictionariesUiState
import app.honmani.reader.ui.dictionaries.DictionariesViewModel
import app.honmani.reader.ui.nextPageInCycle
import app.honmani.reader.ui.onboarding.StarterPackState
import app.honmani.reader.ui.onboarding.messageRes
import app.honmani.reader.ui.opds.CatalogBrowser
import app.honmani.reader.ui.opds.CatalogDialog
import app.honmani.reader.ui.opds.OpdsViewModel
import app.honmani.reader.ui.progress.ProgressViewModel
import app.honmani.reader.ui.progress.milestoneTitle
import app.honmani.reader.ui.rememberWithNotifications
import app.honmani.reader.ui.settings.OcrModelsSettingsScreen
import app.honmani.reader.ui.theme.Haptic
import app.honmani.reader.ui.theme.LocalEInk
import app.honmani.reader.ui.theme.LocalMotionEnabled
import app.honmani.reader.ui.theme.MotionSpinner
import app.honmani.reader.ui.theme.motionEffects
import app.honmani.reader.ui.theme.motionScrollToPage
import app.honmani.reader.ui.theme.motionSpatial
import app.honmani.reader.ui.theme.rememberHaptics
import kotlin.time.TimeSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** File managers report EPUBs and Aozora text files under many types; the importer checks. */
private val BOOK_FILES = FileKind(mimeTypes = listOf("*/*"), extensions = listOf("epub", "txt", "pdf", "cbz"))

/** Where the first-start screen asked for a first book: the phone's files or a book server. */
enum class AddBookStart { FILES, SERVER, FREE_BOOKS, MANGA }

/** The library's two pages, to tap or swipe between as those of Words. */
private enum class LibraryShelfMode { BOOKS, MANGA }

/** The app's home: the books in the library. */
@Composable
fun LibraryScreen(
    bottomBar: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LibraryViewModel = viewModel(factory = LibraryViewModel.factory(LocalHonmaniContainer.current)),
    opds: OpdsViewModel = viewModel(factory = OpdsViewModel.factory(LocalHonmaniContainer.current)),
    progress: ProgressViewModel = viewModel(factory = ProgressViewModel.factory(LocalHonmaniContainer.current)),
    dictionaries: DictionariesViewModel = viewModel(factory = DictionariesViewModel.factory(LocalHonmaniContainer.current)),
    /** Adds a book right away, from the first-start screen; null: nothing to do. */
    addBookOnStart: AddBookStart? = null,
    onAddBookStarted: () -> Unit = {},
    /** Opens the Progress tab, from a milestone's notice. */
    onShowProgress: () -> Unit = {},
    /** Counts taps on the Library tab while it is open: each one goes to the other page. */
    pageCycle: Int = 0,
    /** Opens Settings → Dictionaries, from a book's difficulty while none is installed. */
    onOpenDictionaries: () -> Unit = {},
    /** Opens a manga series detail screen. */
    onOpenMangaSeries: (String) -> Unit = {},
    /** Opens a manga chapter directly in the viewer. */
    onOpenMangaChapter: (seriesId: String, chapterKey: String) -> Unit = { _, _ -> },
    /** Something else is open over the library, such as a manga: what is to be celebrated waits. */
    covered: Boolean = false,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val autoImport by viewModel.autoImport.collectAsStateWithLifecycle()
    val opdsState by opds.uiState.collectAsStateWithLifecycle()
    val canRefresh by viewModel.canRefresh.collectAsStateWithLifecycle(false)
    val refreshing by viewModel.refreshing.collectAsStateWithLifecycle()
    val shelfSettings = LocalHonmaniContainer.current.mangaShelfSettings
    val motionOn = LocalMotionEnabled.current
    val shelfPager = rememberPagerState(initialPage = if (shelfSettings.open.value) LibraryShelfMode.MANGA.ordinal else LibraryShelfMode.BOOKS.ordinal) {
        LibraryShelfMode.entries.size
    }
    // The page left open is the one the library opens on next time.
    LaunchedEffect(shelfPager) {
        snapshotFlow { shelfPager.settledPage }.collect { shelfSettings.setOpen(it == LibraryShelfMode.MANGA.ordinal) }
    }
    // The tab's symbol and name change with the tap, not when the slide has ended.
    LaunchedEffect(shelfPager) {
        snapshotFlow { shelfPager.targetPage }.collect { shelfSettings.setNamed(it == LibraryShelfMode.MANGA.ordinal) }
    }
    // The colours, too; under a finger once it lets go, or they would change back and forth with it.
    val dragged by shelfPager.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(shelfPager) {
        snapshotFlow { shelfPager.targetPage.takeUnless { dragged } }.filterNotNull()
            .collect { shelfSettings.setTinted(it == LibraryShelfMode.MANGA.ordinal) }
    }
    // Left for another tab in the middle of the slide: the page it was going to.
    DisposableEffect(shelfPager) { onDispose { shelfSettings.setOpen(shelfPager.targetPage == LibraryShelfMode.MANGA.ordinal) } }
    LaunchedEffect(viewModel) {
        viewModel.mangaImported.collect {
            // On its own: a swipe meanwhile ends the scrolling, not the listening.
            launch { shelfPager.motionScrollToPage(LibraryShelfMode.MANGA.ordinal, motionOn) }
        }
    }
    val firstPageCycle = remember { pageCycle }
    LaunchedEffect(pageCycle) {
        if (pageCycle != firstPageCycle) shelfPager.motionScrollToPage(nextPageInCycle(shelfPager.targetPage, LibraryShelfMode.entries.size), motionOn)
    }
    // The page that downloads the manga text recognition, opened from the manga page.
    var ocrModels by rememberSaveable { mutableStateOf(false) }
    var choosingSource by rememberSaveable { mutableStateOf(false) }
    // The free books catalogue (Aozora Bunko) replaces the library while it is open.
    var freeBooks by rememberSaveable { mutableStateOf(false) }
    // Text taken from the clipboard, waiting for a title; not saved, it can be megabytes.
    var pastedText by remember { mutableStateOf<String?>(null) }
    val clipboardText = rememberClipboardText()
    val pasteScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val picker = rememberFilesPicker(BOOK_FILES) { files ->
        viewModel.add(files.map { it.handle })
    }
    val folderPicker = rememberFolderPicker {
        viewModel.importFolder(it.handle)
    }
    val exportPicker = rememberFolderPicker {
        viewModel.exportLibrary(it.handle)
    }
    // A book's audiobook (audio and subtitles) into a folder the reader picks.
    var exportingAudiobook by rememberSaveable { mutableStateOf<Long?>(null) }
    val audiobookPicker = rememberFolderPicker {
        val id = exportingAudiobook
        exportingAudiobook = null
        if (id != null) viewModel.exportAudiobook(id, it.handle)
    }
    // Books that appeared in the watched folder since the library was last open.
    LaunchedEffect(viewModel) { viewModel.scanWatchedFolder() }
    val addManga = rememberMangaFolderAdder()
    LaunchedEffect(addBookOnStart) {
        when (addBookOnStart) {
            AddBookStart.FILES -> picker()
            AddBookStart.SERVER -> opds.startAdding()
            AddBookStart.FREE_BOOKS -> freeBooks = true
            AddBookStart.MANGA -> {
                shelfPager.scrollToPage(LibraryShelfMode.MANGA.ordinal)
                addManga()
            }
            null -> return@LaunchedEffect
        }
        onAddBookStarted()
    }
    // A copy of a book's file where the reader picks (an OPDS download, say), one launcher per type.
    var savingCopy by rememberSaveable { mutableStateOf<Long?>(null) }
    val onCopyPicked: (String) -> Unit = { uri ->
        val id = savingCopy
        savingCopy = null
        if (id != null) viewModel.saveCopy(id, uri)
    }
    val saveEpub = rememberSavePicker("application/epub+zip", onCopyPicked)
    val saveText = rememberSavePicker("text/plain", onCopyPicked)
    val saveCopy: (LibraryBook) -> Unit = { book ->
        savingCopy = book.id
        val name = LibraryViewModel.copyFileName(book.title, book.format)
        if (book.format == BookFormat.TXT) saveText(name) else saveEpub(name)
    }

    // Of the manga folders, whichever page is shown.
    val mangaFolders = LocalHonmaniContainer.current.mangaFolders
    LaunchedEffect(mangaFolders) {
        mangaFolders.results.collect { result ->
            val message = when {
                result.failed -> getString(Res.string.manga_scan_failed)
                result.unreadable > 0 -> getString(Res.string.manga_scan_unreadable)
                else -> listOfNotNull(
                    getPluralString(Res.plurals.manga_scan_done, result.series, result.series),
                    result.fromMihon.takeIf { it > 0 }?.let { getPluralString(Res.plurals.manga_scan_from_mihon, it, it) },
                ).joinToString(" · ")
            }
            launch { snackbarHostState.showSnackbar(message) }
        }
    }

    // Notices are shown one at a time; each waits until the previous snackbar is gone.
    // Paired with a sequence number so consecutive identical messages still restart the effect.
    var notice by remember { mutableStateOf<Pair<Long, LibraryNotice>?>(null) }
    LaunchedEffect(viewModel) {
        var nextId = 0L
        viewModel.notices.collect {
            notice = ++nextId to it
            snapshotFlow { notice }.first { current -> current == null }
        }
    }
    val currentNotice = notice
    val noticeText = currentNotice?.second?.let { noticeText(it) }
    val retryLabel = stringResource(Res.string.onboarding_retry)
    val undoLabel = stringResource(Res.string.action_undo)
    val showLabel = stringResource(Res.string.library_show_added)
    // The book a "Show" took the reader to: it gets a highlight for a moment.
    var highlightedBook by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(currentNotice?.first) {
        if (currentNotice != null && noticeText != null) {
            // A failure that can be repeated gets a Retry action; failures stay up longer than a plain notice.
            val failed = currentNotice.second
            val retry: (() -> Unit)? = when (failed) {
                is LibraryNotice.ReaderFailed -> failed.bookId?.let { id -> { viewModel.open(id) } }
                is LibraryNotice.ResetFailed -> failed.bookId?.let { id -> { viewModel.resetProgress(id) } }
                else -> null
            }
            // "Mark as finished" can be taken back: an Undo action, as long as the other Undo snackbars.
            val undo: (() -> Unit)? = when (failed) {
                is LibraryNotice.MarkedFinished -> {
                    { viewModel.undoFinished(failed.bookId, failed.previousFinishedAt) }
                }
                is LibraryNotice.MarkedFinishedBooks -> {
                    { viewModel.undoFinished(failed.previous) }
                }
                else -> null
            }
            // New books sit behind the opened ones, so the notice offers to show where they went.
            val show: (() -> Unit)? = (failed as? LibraryNotice.BooksAdded)?.let { added ->
                {
                    viewModel.showBook(added.lastId)
                    highlightedBook = added.lastId
                    pasteScope.launch { shelfPager.motionScrollToPage(LibraryShelfMode.BOOKS.ordinal, motionOn) }
                }
            }
            val longLived = retry != null || undo != null || failed is LibraryNotice.ReaderFailed ||
                failed is LibraryNotice.ResetFailed || failed is LibraryNotice.CopyFailed ||
                (failed is LibraryNotice.AudiobookExport && failed.result !is AudiobookExportResult.Saved)
            val result = snackbarHostState.showSnackbar(
                message = noticeText,
                actionLabel = if (retry != null) retryLabel else if (undo != null) undoLabel else if (show != null) showLabel else null,
                withDismissAction = retry != null,
                duration = if (longLived) SnackbarDuration.Long else SnackbarDuration.Short,
            )
            notice = null
            if (result == SnackbarResult.ActionPerformed) (retry ?: undo ?: show)?.invoke()
        }
    }

    // A book just finished: its end card, with a next book to read.
    val finished by viewModel.finishCard.collectAsStateWithLifecycle()
    val finishCard = finished.takeUnless { covered }
    val finishCardComing by viewModel.finishCardComing.collectAsStateWithLifecycle()
    finishCard?.let { card ->
        val facts by remember(card.bookId) { viewModel.finishFacts(card.bookId) }.collectAsStateWithLifecycle(FinishFacts())
        FinishCardDialog(
            card = card,
            facts = facts,
            onOpenNext = { viewModel.closeFinishCard(openNext = true) },
            onClose = { viewModel.closeFinishCard(openNext = false) },
        )
    }

    val browsing = opdsState.browsing

    // The starter dictionaries failed to download after the first-start screen was left: say so once
    // (Settings, Dictionaries, shows it too), with a way to retry. Nothing while it runs or after it finished.
    val dictionariesState by dictionaries.uiState.collectAsStateWithLifecycle()
    val starterFailure = StarterPackState.failedDownload(dictionariesState)
    val starterFailureText = starterFailure?.takeIf { !freeBooks && browsing == null }
        ?.let { stringResource(Res.string.library_dictionaries_failed, stringResource(it.reason.messageRes())) }
    val withNotifications = rememberWithNotifications()
    LaunchedEffect(starterFailure?.id, starterFailureText != null) {
        val failure = starterFailure
        if (starterFailureText == null || failure == null || failure.id == dictionaries.announcedFailure) return@LaunchedEffect
        dictionaries.announcedFailure = failure.id
        val result = snackbarHostState.showSnackbar(
            message = starterFailureText,
            actionLabel = retryLabel,
            withDismissAction = true,
            duration = SnackbarDuration.Long,
        )
        if (result == SnackbarResult.ActionPerformed) {
            val pack = DictionaryCatalog.starterPack(false) + DictionaryCatalog.starterPack(true)
            withNotifications { dictionaries.retryFailed(pack) }
        }
    }

    // Milestones reached since the library was last on screen, quietly, once the books show and a finished book has had its card.
    val milestones by progress.pending.collectAsStateWithLifecycle()
    val libraryShown = !covered && !freeBooks && !ocrModels && browsing == null && finishCard == null && !finishCardComing
    val milestoneText = milestones.takeIf { libraryShown && it.isNotEmpty() }?.let {
        if (it.size == 1) {
            stringResource(Res.string.milestone_reached, milestoneTitle(it.single()))
        } else {
            pluralStringResource(Res.plurals.milestones_reached, it.size, it.size)
        }
    }
    val viewProgress = stringResource(Res.string.action_view_progress)
    val haptics = rememberHaptics()
    val uiSounds = LocalHonmaniContainer.current.uiSounds
    var buzzedMoments by rememberSaveable { mutableStateOf(emptyList<String>()) }
    LaunchedEffect(finishCard?.bookId) {
        val card = finishCard ?: return@LaunchedEffect
        val key = "f:${card.bookId}"
        if (key !in buzzedMoments) {
            buzzedMoments = buzzedMoments + key
            haptics.perform(Haptic.Confirm)
            uiSounds.play(UiSound.MILESTONE)
        }
    }
    // A level reached since the last one announced: after the milestones and a finished book, one at a time.
    val levelMoment by progress.levelMoment.collectAsStateWithLifecycle()
    val progressState by progress.uiState.collectAsStateWithLifecycle()
    val reachedLevel = levelMoment
    val currentLevel = progressState?.level
    if (libraryShown && milestones.isEmpty() && reachedLevel != null && currentLevel != null) {
        LevelUpDialog(
            moment = reachedLevel,
            level = currentLevel,
            onReached = {
                haptics.perform(Haptic.Confirm)
                uiSounds.play(UiSound.LEVEL_UP)
            },
            onShowProgress = {
                progress.levelCelebrated(reachedLevel.level)
                onShowProgress()
            },
            onDismiss = { progress.levelCelebrated(reachedLevel.level) },
        )
    }
    // The banner shown now (null: none) and what became of it: a tap opens Progress, a swipe or the
    // timeout only hides it. Either way it counts as seen, but leaving the library before anyone can have read it keeps it for next time.
    var banner by remember { mutableStateOf<String?>(null) }
    var bannerMilestone by remember { mutableStateOf<Milestone?>(null) }
    var bannerOpened by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(milestoneText) {
        if (milestoneText == null) {
            banner = null
        } else {
            val momentKey = "m:" + milestones.joinToString(",") { it.id }
            if (momentKey !in buzzedMoments) {
                buzzedMoments = buzzedMoments + momentKey
                haptics.perform(Haptic.Confirm)
                uiSounds.play(UiSound.MILESTONE)
            }
            val showingMilestones = milestones
            bannerOpened = null
            bannerMilestone = showingMilestones.maxByOrNull { it.goal }
            banner = milestoneText
            val since = TimeSource.Monotonic.markNow()
            val opened = try {
                withTimeoutOrNull(BANNER_MS) { snapshotFlow { bannerOpened }.first { it != null } }
            } finally {
                if (since.elapsedNow().inWholeMilliseconds >= BANNER_READ_MS) progress.shown(showingMilestones)
            }
            banner = null
            progress.shown(showingMilestones)
            if (opened == true) onShowProgress()
        }
    }

    if (ocrModels) {
        OcrModelsSettingsScreen(onBack = { ocrModels = false })
    } else if (freeBooks) {
        AozoraScreen(
            onBack = { freeBooks = false },
            onBook = {
                freeBooks = false
                viewModel.addDownloaded(it.fileName, it.bytes)
            },
        )
    } else if (browsing != null) {
        CatalogBrowser(
            state = browsing,
            downloads = opdsState.downloads,
            inLibrary = opdsState.inLibrary,
            onBack = { opds.back() },
            onDone = opds::close,
            onOpenFeed = opds::openFeed,
            onOpenJapanese = opds::openJapanese,
            onDownload = opds::download,
            onCancelDownload = { opds.cancelDownload(it.id) },
            onOpenBook = { entry ->
                pasteScope.launch {
                    if (entry.comic != null) {
                        opds.chapter(entry)?.let { onOpenMangaChapter(it.series, it.chapter) }
                    } else {
                        opds.libraryBookId(entry.id)?.let { viewModel.open(it) }
                    }
                }
            },
            onSearch = opds::search,
            onLoadMore = opds::loadMore,
            onRetry = opds::retry,
            onChangeLogin = { opds.startEditing(browsing.catalog) },
            thumbnail = opds::thumbnail,
            offerOlderBooks = opdsState.catalogs.any { it.id == browsing.catalog.id && it.offerOlderBooks },
            onImportOlder = opds::importOlder,
            series = opdsState.series,
            onDownloadSeries = opds::downloadSeries,
            onCancelSeries = opds::cancelSeries,
            onFollowSeries = opds::followSeries,
        )
    } else {
        val container = LocalHonmaniContainer.current
        val grades by container.difficultyStore.grades.collectAsStateWithLifecycle()
        val showDifficulty by container.appearanceSettings.showDifficulty.collectAsStateWithLifecycle()
        val pdfOcrState by container.pdfOcrScheduler.state.collectAsStateWithLifecycle()
        val searchingPages = remember { mutableStateListOf(false, false) }
        Box(modifier = modifier.background(MaterialTheme.colorScheme.background)) {
        Column(modifier = Modifier.fillMaxSize()) {
        PageTabRow(
            labels = listOf(stringResource(Res.string.library_shelf_books), stringResource(Res.string.library_shelf_manga)),
            selected = shelfPager.targetPage,
            onSelect = { pasteScope.launch { shelfPager.motionScrollToPage(it, motionOn) } },
        )
        HorizontalPager(
            state = shelfPager,
            flingBehavior = PagerDefaults.flingBehavior(shelfPager, snapAnimationSpec = motionSpatial()),
            userScrollEnabled = !searchingPages[shelfPager.currentPage],
            modifier = Modifier.weight(1f).fillMaxWidth().consumeWindowInsets(WindowInsets.statusBars),
        ) { page ->
        if (page == LibraryShelfMode.MANGA.ordinal) {
            MangaShelfScreen(
                onOpenSeries = onOpenMangaSeries,
                onOpenChapter = onOpenMangaChapter,
                onOpenModels = { ocrModels = true },
                servers = opdsState.catalogs,
                onOpenServer = opds::openCatalog,
                onEditServer = { opds.startEditing(it, forManga = true) },
                onAddServer = { opds.startAdding(forManga = true) },
                onSearching = { searchingPages[page] = it },
                messages = snackbarHostState,
                libraryScope = pasteScope,
                showMessages = page == shelfPager.currentPage,
            )
        } else {
        val shelfAsList by container.appearanceSettings.shelfAsList.collectAsStateWithLifecycle()
        val coverSize by container.appearanceSettings.coverSize.collectAsStateWithLifecycle()
        LibraryContent(
            difficulty = { book ->
                if (showDifficulty) grades[book.contentHash]?.difficulty?.score?.takeIf { it > 0 } else null
            },
            uiState = uiState,
            autoImport = autoImport,
            snackbarHostState = snackbarHostState,
            showMessages = page == shelfPager.currentPage,
            onAdd = { choosingSource = true },
            onFreeBooks = { freeBooks = true },
            onSample = viewModel::addSample,
            dictionaryNeed = when {
                StarterPackState.isDownloading(dictionariesState) -> DictionaryNeed.DOWNLOADING
                (dictionariesState as? DictionariesUiState.Loaded)?.dictionaries?.isEmpty() == true -> DictionaryNeed.MISSING
                else -> DictionaryNeed.NONE
            },
            onCancelBatch = viewModel::cancelBatch,
            onCancelAutoImport = viewModel::cancelAutoImport,
            onOpen = { viewModel.open(it) },
            onOpenListening = { viewModel.open(it, listen = true) },
            onRemove = viewModel::remove,
            onResetProgress = viewModel::resetProgress,
            onMarkFinished = viewModel::markFinished,
            onSetHidden = viewModel::setHidden,
            onRemoveBooks = viewModel::remove,
            onMarkBooksFinished = viewModel::markFinished,
            onSetBooksHidden = viewModel::setHidden,
            onMoveBooksToFolder = viewModel::moveToFolder,
            onCreateFolderFor = viewModel::createFolderFor,
            onSaveCopy = saveCopy,
            audiobookExportable = { viewModel.audiobookExportable(it.contentHash) },
            onExportAudiobook = { book ->
                exportingAudiobook = book.id
                audiobookPicker()
            },
            onFilter = viewModel::setFilter,
            onSelectFolder = viewModel::selectFolder,
            onOpenDictionaries = onOpenDictionaries,
            onSetFoldersOpen = viewModel::setFoldersOpen,
            onCreateFolder = viewModel::createFolder,
            onRenameFolder = viewModel::renameFolder,
            onDeleteFolder = viewModel::deleteFolder,
            onMoveToFolder = viewModel::moveToFolder,
            onShowHidden = viewModel::showHidden,
            onSearch = viewModel::search,
            onSort = viewModel::setSort,
            onHideFinished = viewModel::setHideFinished,
            asList = shelfAsList,
            onAsList = container.appearanceSettings::setShelfAsList,
            coverSize = coverSize,
            onCoverSize = container.appearanceSettings::setCoverSize,
            onStacks = viewModel::setStacks,
            onStackAllSeries = viewModel::stackAllSeries,
            onOpenStack = viewModel::openStack,
            onTakeApart = viewModel::takeApart,
            onDismissContinue = viewModel::dismissContinue,
            highlightedBook = highlightedBook,
            onHighlightDone = { highlightedBook = null },
            pdfOcrState = pdfOcrState,
            onCancelPdfOcr = container.pdfOcrScheduler::cancel,
            onDismissPdfOcr = container.pdfOcrScheduler::dismissFinished,
            onSearching = { searchingPages[page] = it },
            onRefresh = if (canRefresh) viewModel::refresh else null,
            refreshing = refreshing,
        )
        }
        }
        // Below both pages, so it stays put while they are swiped. The keyboard covers it while searching.
        if (!searchingPages[shelfPager.targetPage]) bottomBar()
        }
        MomentBanner(
            text = banner,
            // Of several, the one that took the most.
            milestone = bannerMilestone,
            actionLabel = viewProgress,
            onOpen = { bannerOpened = true },
            onDismiss = { if (bannerOpened == null) bannerOpened = false },
            modifier = Modifier.align(Alignment.TopCenter),
        )
        }
    }

    val pendingPdf by viewModel.pendingPdfOcr.collectAsStateWithLifecycle()
    pendingPdf?.let { pdf ->
        val container = LocalHonmaniContainer.current
        val ocrModelsInstalled by container.ocrModelStore.isInstalled.collectAsStateWithLifecycle()
        val startOcr = {
            viewModel.dismissPendingPdfOcr(deleteFile = false)
            withNotifications {
                container.pdfOcrScheduler.enqueue(pdf.file, pdf.title, pdf.sourceHash, pdf.pageCount)
            }
        }
        PdfOcrConfirmSheet(
            fileName = pdf.fileName,
            pageCount = pdf.pageCount,
            modelsInstalled = ocrModelsInstalled,
            onDownloadAndStart = startOcr,
            onStart = startOcr,
            onDismiss = { viewModel.dismissPendingPdfOcr(deleteFile = true) },
        )
    }

    pastedText?.let { text ->
        PasteTextDialog(
            text = text,
            suggestedTitle = SharedText.title(null, text, stringResource(Res.string.shared_text_title, java.time.LocalDate.now().toString())),
            onAdd = { title ->
                pastedText = null
                viewModel.addText(text, title.ifBlank { null })
            },
            onDismiss = { pastedText = null },
        )
    }

    if (choosingSource) {
        AddBookSheet(
            catalogs = opdsState.catalogs,
            onRefresh = if (canRefresh) {
                {
                    choosingSource = false
                    viewModel.refresh()
                }
            } else {
                null
            },
            onPickFiles = {
                choosingSource = false
                picker()
            },
            onOpenCatalog = {
                choosingSource = false
                opds.openCatalog(it)
            },
            onEditCatalog = {
                choosingSource = false
                opds.startEditing(it)
            },
            onAddCatalog = {
                choosingSource = false
                opds.startAdding()
            },
            onPickFolder = {
                choosingSource = false
                folderPicker()
            },
            onFreeBooks = {
                choosingSource = false
                freeBooks = true
            },
            onPasteText = {
                choosingSource = false
                pasteScope.launch {
                    val text = clipboardText()
                    if (text.isNullOrBlank()) viewModel.addText(null, null) else pastedText = text
                }
            },
            onExport = {
                choosingSource = false
                exportPicker()
            },
            onDismiss = { choosingSource = false },
        )
    }

    opdsState.editor?.let { editor ->
        key(editor.id) {
            CatalogDialog(
                editor = editor,
                onSave = opds::saveCatalog,
                onDelete = { editor.id?.let(opds::deleteCatalog) },
                onDismiss = opds::dismissEditor,
            )
        }
    }
}

@Composable
private fun LibraryContent(
    uiState: LibraryUiState,
    snackbarHostState: SnackbarHostState,
    /** Messages belong to both pages of the library and appear on the one in view. */
    showMessages: Boolean = true,
    autoImport: AutoImportStatus? = null,
    onAdd: () -> Unit,
    onFreeBooks: () -> Unit = {},
    onSample: () -> Unit = {},
    dictionaryNeed: DictionaryNeed = DictionaryNeed.NONE,
    onCancelBatch: () -> Unit = {},
    onCancelAutoImport: () -> Unit = {},
    onOpen: (id: Long) -> Unit,
    /** Opens the book and starts its audiobook ("Continue listening"). */
    onOpenListening: (id: Long) -> Unit = onOpen,
    /** Removes a book; its reading statistics too if the flag is set. */
    onRemove: (id: Long, deleteStatistics: Boolean) -> Unit,
    onResetProgress: (id: Long) -> Unit,
    onMarkFinished: (id: Long) -> Unit,
    onFilter: (ReadingStatus?) -> Unit,
    onSearch: (String) -> Unit,
    /** Whether the search is open: the tabs below make room for the keyboard. */
    onSearching: (Boolean) -> Unit = {},
    /** Pulling the shelf down looks for new books; null: nothing is set up that could have some. */
    onRefresh: (() -> Unit)? = null,
    refreshing: Boolean = false,
    modifier: Modifier = Modifier,
    onSetHidden: (id: Long, hidden: Boolean) -> Unit = { _, _ -> },
    onSaveCopy: (LibraryBook) -> Unit = {},
    /** Whether the book has an audiobook that can be exported (checked when its sheet opens). */
    audiobookExportable: suspend (LibraryBook) -> Boolean = { false },
    onExportAudiobook: (LibraryBook) -> Unit = {},
    onShowHidden: (Boolean) -> Unit = {},
    onSelectFolder: (Long?) -> Unit = {},
    onSetFoldersOpen: (Boolean) -> Unit = {},
    /** Makes a folder (and puts the book in it); the last argument gets what came of the name. */
    onCreateFolder: (name: String, bookId: Long?, done: (FolderResult) -> Unit) -> Unit = { _, _, _ -> },
    onRenameFolder: (id: Long, name: String, done: (FolderResult) -> Unit) -> Unit = { _, _, _ -> },
    onDeleteFolder: (id: Long) -> Unit = {},
    onMoveToFolder: (bookId: Long, folderId: Long?) -> Unit = { _, _ -> },
    /** The same for several selected books at once. */
    onRemoveBooks: (ids: Collection<Long>, deleteStatistics: Boolean) -> Unit = { _, _ -> },
    onMarkBooksFinished: (ids: Collection<Long>) -> Unit = {},
    onSetBooksHidden: (ids: Collection<Long>, hidden: Boolean) -> Unit = { _, _ -> },
    onMoveBooksToFolder: (ids: Collection<Long>, folderId: Long?) -> Unit = { _, _ -> },
    onCreateFolderFor: (name: String, ids: Collection<Long>, done: (FolderResult) -> Unit) -> Unit = { _, _, _ -> },
    /** The difficulty to show on a cover; null for none. */
    difficulty: (LibraryBook) -> Int? = { null },
    onSort: (LibrarySort) -> Unit = {},
    onHideFinished: (Boolean) -> Unit = {},
    /** The shelf is a list instead of covers. */
    asList: Boolean = false,
    onAsList: (Boolean) -> Unit = {},
    coverSize: CoverSize = CoverSize.MEDIUM,
    onCoverSize: (CoverSize) -> Unit = {},
    onStacks: (ShelfStacks) -> Unit = {},
    onStackAllSeries: () -> Unit = {},
    /** Shows the books of a stack; null: the shelf again. */
    onOpenStack: (String?) -> Unit = {},
    onTakeApart: (ShelfItem.Stack) -> Unit = {},
    onDismissContinue: () -> Unit = {},
    /** A book to scroll to and mark for a moment (after "Show" on an added book); null: none. */
    highlightedBook: Long? = null,
    /** The highlight ran its time. */
    onHighlightDone: () -> Unit = {},
    onOpenDictionaries: () -> Unit = {},
    pdfOcrState: PdfOcrJobState = PdfOcrJobState.Idle,
    onCancelPdfOcr: (String) -> Unit = {},
    onDismissPdfOcr: () -> Unit = {},
) {
    var pendingRemove by remember { mutableStateOf<LibraryBook?>(null) }
    val scope = rememberCoroutineScope()
    val removedMessage = pendingRemove?.let { stringResource(Res.string.book_removed, it.title) }
    var pendingReset by remember { mutableStateOf<LibraryBook?>(null) }
    var detailsFor by rememberSaveable { mutableStateOf<Long?>(null) }
    var renamingFolder by remember { mutableStateOf<LibraryFolder?>(null) }
    var deletingFolder by remember { mutableStateOf<LibraryFolder?>(null) }
    var creatingFolder by remember { mutableStateOf(false) }
    var searching by rememberSaveable { mutableStateOf(false) }
    val books = uiState.books
    // Selected books (a long press starts selecting); while any are, the selection bar replaces the toolbar.
    var selected by rememberSaveable(stateSaver = SelectionSaver) { mutableStateOf(emptySet<Long>()) }
    val selecting = selected.isNotEmpty()
    var pendingRemoveMany by remember { mutableStateOf<Set<Long>?>(null) }
    var pickingFolderForSelection by remember { mutableStateOf(false) }
    var namingFolderForSelection by remember { mutableStateOf(false) }
    // Books that leave the shelf (removed, hidden, filtered out) leave the selection.
    LaunchedEffect(books) {
        val shown = books?.mapTo(HashSet()) { it.id } ?: return@LaunchedEffect
        if (!shown.containsAll(selected)) selected = selected.filterTo(LinkedHashSet()) { it in shown }
    }
    val toggle: (Long) -> Unit = { id -> selected = if (id in selected) selected - id else selected + id }
    val shelfState = rememberLazyGridState()
    val openStack = uiState.openStack
    // An opened stack starts at its top, and the shelf keeps its place behind it.
    val gridState = if (openStack == null) shelfState else remember(openStack.key) { LazyGridState() }
    // Unless the stack moved, by reading one of its books: then the shelf follows it, or the series would seem to be gone.
    var openedStack by rememberSaveable { mutableStateOf<String?>(null) }
    var openedStackAt by rememberSaveable { mutableStateOf(0) }
    val openStackOf: (ShelfItem.Stack) -> Unit = { stack ->
        openedStack = stack.key
        openedStackAt = uiState.items.indexOf(stack)
        onOpenStack(stack.key)
    }
    LaunchedEffect(openStack == null) {
        val key = openedStack
        if (openStack != null || key == null) return@LaunchedEffect
        openedStack = null
        BookStacks.movedTo(uiState.items, key, openedStackAt)?.let { shelfState.scrollToItem(it) }
    }
    // A new order or filter starts at the top; coming back from a book keeps the place.
    var shownOrder by rememberSaveable { mutableStateOf(uiState.sort to uiState.filter) }
    val motion = LocalMotionEnabled.current
    LaunchedEffect(uiState.sort, uiState.filter) {
        val order = uiState.sort to uiState.filter
        if (order != shownOrder) {
            shownOrder = order
            gridState.scrollToItem(0)
        }
    }
    // At the top, the shelf stays at the top when another book comes first: the one just read, or a new one.
    val firstBook = uiState.items.firstOrNull()?.itemKey
    var shownFirst by remember(gridState) { mutableStateOf(firstBook) }
    if (firstBook != shownFirst) {
        shownFirst = firstBook
        if (Snapshot.withoutReadObservation { gridState.firstVisibleItemIndex } == 0) gridState.requestScrollToItem(0)
    }
    // After the effect above, which scrolls to the top when "Show" leaves a filter: the later scroll wins.
    // The shelf may still be changing when the highlight is set: scroll once the book is in it.
    val highlightIndex = if (highlightedBook == null) -1 else uiState.items.indexOfFirst { item -> item.books.any { it.id == highlightedBook } }
    LaunchedEffect(highlightedBook, highlightIndex >= 0) {
        if (highlightedBook == null || highlightIndex < 0) return@LaunchedEffect
        if (motion) gridState.animateScrollToItem(highlightIndex) else gridState.scrollToItem(highlightIndex)
    }
    LaunchedEffect(highlightedBook) {
        if (highlightedBook == null) return@LaunchedEffect
        delay(HIGHLIGHT_MS)
        onHighlightDone()
    }
    PlatformBackHandler(enabled = searching) {
        searching = false
        onSearch("")
    }
    // The hidden shelf is opened like a page (from the end of the library), so back leaves it.
    PlatformBackHandler(enabled = uiState.showHidden && !searching) { onShowHidden(false) }
    PlatformBackHandler(enabled = openStack != null && !searching) { onOpenStack(null) }
    // Declared last, so it comes first: back ends the selection before anything else.
    PlatformBackHandler(enabled = selecting) { selected = emptySet() }

    LaunchedEffect(searching) { onSearching(searching) }
    // The bubble makes room while the reader looks through the shelf.
    val tuck = rememberTuckAway(with(LocalDensity.current) { 24.dp.toPx() })
    LaunchedEffect(uiState.filter, uiState.folderId, uiState.sort, uiState.showHidden, uiState.continueBook?.id) { tuck.show() }

    // A wide window has room above the shelf, and a mouse no thumb: there the row stands on top.
    val onTop = LocalLayoutMode.current == LayoutMode.Expanded
    val folderRow: @Composable () -> Unit = {
        // Only once there is a folder: without one the library looks as it always did.
        // Closed, the chosen folder still shows as one small chip: a filter is never invisible.
        // Animate only this row (never the whole bottom bar) so the toolbar stays anchored below.
        val foldersShown = uiState.totalBooks > 0 && uiState.folders.isNotEmpty() && !uiState.showHidden && !selecting
        val activeFolder = uiState.folders.firstOrNull { it.id == uiState.folderId }
        val folderRowVisible = foldersShown && openStack == null && (uiState.foldersOpen || activeFolder != null)
        val lastFolderBarOpen = remember { BooleanArray(1) }
        val lastActiveFolder = remember { arrayOfNulls<LibraryFolder>(1) }
        if (folderRowVisible) {
            lastFolderBarOpen[0] = uiState.foldersOpen
            lastActiveFolder[0] = activeFolder
        }
        AnimatedVisibility(
            visible = folderRowVisible,
            enter = if (motion) fadeIn(motionEffects()) + expandVertically(motionSpatial()) else EnterTransition.None,
            exit = if (motion) fadeOut(motionEffects()) + shrinkVertically(motionSpatial()) else ExitTransition.None,
        ) {
            if (lastFolderBarOpen[0]) {
                FolderBar(
                    folders = uiState.folders,
                    chosen = uiState.folderId,
                    allCount = uiState.totalBooks - uiState.hiddenCount,
                    onChoose = onSelectFolder,
                    onRename = { renamingFolder = it },
                    onDelete = { deletingFolder = it },
                    onNew = { creatingFolder = true },
                )
            } else {
                lastActiveFolder[0]?.let { folder ->
                    ActiveFolderChip(
                        name = folder.name,
                        onClear = { onSelectFolder(null) },
                        onRename = { renamingFolder = folder },
                        onDelete = { deletingFolder = folder },
                    )
                }
            }
        }
    }
    val stackChip: @Composable () -> Unit = {
        if (openStack != null && !selecting && !searching) {
            val folder = uiState.folders.firstOrNull { it.id == openStack.folderId }
            ActiveFolderChip(
                name = openStack.name,
                onClear = { onOpenStack(null) },
                onRename = folder?.let { { renamingFolder = it } },
                onDelete = folder?.let { { deletingFolder = it } },
            )
        }
    }
    val toolbar: @Composable () -> Unit = {
        if (selecting) {
            SelectionBar(
                count = selected.size,
                hiddenShelf = uiState.showHidden,
                onClear = { selected = emptySet() },
                onSelectAll = { selected = books.orEmpty().mapTo(LinkedHashSet()) { it.id } },
                allSelected = books.orEmpty().all { it.id in selected },
                onSetHidden = {
                    onSetBooksHidden(selected, !uiState.showHidden)
                    selected = emptySet()
                },
                onFolder = { pickingFolderForSelection = true },
                onMarkFinished = {
                    onMarkBooksFinished(selected)
                    selected = emptySet()
                },
                onRemove = {
                    val single = selected.singleOrNull()
                    if (single != null) {
                        pendingRemove = books?.firstOrNull { it.id == single }
                    } else {
                        pendingRemoveMany = selected
                    }
                },
                onDetails = selected.singleOrNull()?.let { id ->
                    {
                        detailsFor = id
                        selected = emptySet()
                    }
                },
            )
        } else if (uiState.totalBooks > 0) {
            LibraryToolbar(
                uiState = uiState,
                searching = searching,
                onStartSearch = {
                    searching = true
                    if (!uiState.showHidden) onFilter(null)
                },
                onEndSearch = {
                    searching = false
                    onSearch("")
                },
                onSearch = onSearch,
                onFilter = onFilter,
                onShowHidden = onShowHidden,
                onAdd = onAdd,
                onSort = onSort,
                onHideFinished = onHideFinished,
                asList = asList,
                onAsList = onAsList,
                coverSize = coverSize,
                onCoverSize = onCoverSize,
                onStacks = onStacks,
                onStackAllSeries = onStackAllSeries,
                onToggleFolders = { onSetFoldersOpen(!uiState.foldersOpen) },
            )
        }
    }
    Scaffold(
        modifier = modifier.nestedScroll(tuck),
        // On a phone nothing is on top: everything is within thumb reach at the bottom.
        topBar = {
            if (onTop) {
                Column {
                    toolbar()
                    folderRow()
                    stackChip()
                }
            }
        },
        bottomBar = {
            // While searching the tabs are gone, so the field keeps clear of the system's own bar.
            Column(modifier = Modifier.imePadding().then(if (searching) Modifier.navigationBarsPadding() else Modifier)) {
                // No background: the buttons float over the covers, which fade out towards the
                // tabs so the buttons stay readable (solid background on E-ink).
                val fade = MaterialTheme.colorScheme.background
                val eInk = LocalEInk.current
                Column(
                    modifier = Modifier
                        .then(
                            if (eInk) {
                                Modifier.background(fade)
                            } else {
                                Modifier.background(
                                    Brush.verticalGradient(
                                        0f to fade.copy(alpha = 0f),
                                        0.55f to fade.copy(alpha = 0.85f),
                                        1f to fade,
                                    ),
                                )
                            },
                        ),
                ) {
                    // Kept for the exit animation when it goes (a book finished, or searching).
                    val lastContinue = remember { arrayOfNulls<LibraryBook>(1) }
                    uiState.continueBook?.let { lastContinue[0] = it }
                    AnimatedVisibility(
                        visible = uiState.continueBook != null && !searching && !selecting,
                        enter = if (motion) fadeIn(motionEffects()) + expandVertically(motionSpatial()) else EnterTransition.None,
                        exit = if (motion) fadeOut(motionEffects()) + shrinkVertically(motionSpatial()) else ExitTransition.None,
                        modifier = Modifier.tucksAway(tuck.tucked),
                    ) {
                        lastContinue[0]?.let { book ->
                            val listening = uiState.continueListening
                            ContinueBubble(
                                book,
                                listening = listening,
                                onOpen = { if (listening) onOpenListening(book.id) else onOpen(book.id) },
                                onDismiss = onDismissContinue,
                            )
                        }
                    }
                    if (!onTop) {
                        folderRow()
                        stackChip()
                        toolbar()
                    }
                }
            }
        },
        snackbarHost = { if (showMessages) SwipeableSnackbarHost(snackbarHostState, Modifier.padding(bottom = ABOVE_TOOLBAR)) },
    ) { padding ->
        // Only the top inset: the covers scroll on under the floating toolbar, and the grid's
        // bottom padding lets the last row come up above it.
        val bottomInset = padding.calculateBottomPadding()
        val showHiddenLink = uiState.hiddenCount > 0 && !uiState.showHidden && !searching
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = padding.calculateTopPadding()),
        ) {
            if (pdfOcrState !is PdfOcrJobState.Idle) {
                PdfOcrProgressCard(
                    state = pdfOcrState,
                    onCancel = onCancelPdfOcr,
                    onDismiss = onDismissPdfOcr,
                    onOpen = { id ->
                        onDismissPdfOcr()
                        onOpen(id)
                    },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            uiState.adding?.let { AddingRow(stringResource(Res.string.library_adding, it)) }
            uiState.batch?.let { BatchRow(it, onCancelBatch) }
            if (refreshing && autoImport == null) AddingRow(stringResource(Res.string.library_refreshing))
            autoImport?.let {
                AddingRow(
                    text = stringResource(Res.string.library_auto_importing, it.catalogTitle, it.bookTitle),
                    progress = it.progress,
                    detail = if (it.added > 0) {
                        pluralStringResource(Res.plurals.library_auto_imported, it.added, it.added)
                    } else {
                        null
                    },
                    onCancel = onCancelAutoImport,
                )
            }
            when {
                books == null -> Box(Modifier.fillMaxSize().padding(bottom = bottomInset), contentAlignment = Alignment.Center) {
                    MotionSpinner()
                }
                uiState.totalBooks == 0 -> if (uiState.adding == null) {
                    Box(Modifier.padding(bottom = bottomInset)) { EmptyLibrary(onAdd, onFreeBooks, onSample, dictionaryNeed, onOpenDictionaries) }
                }
                // Centred like the first-start empty library and the spinner.
                books.isEmpty() -> Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = bottomInset),
                ) {
                    val statusFilter = uiState.filter
                    Text(
                        text = stringResource(emptyShelfText(uiState)),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                    )
                    if (uiState.query.isNotBlank()) {
                        FilledTonalButton(onClick = { onSearch("") }) {
                            Text(stringResource(Res.string.words_search_clear))
                        }
                    }
                    if (statusFilter != null || (uiState.folderId != null && uiState.query.isBlank()) || uiState.searchNarrowed) {
                        OutlinedButton(
                            onClick = {
                                onShowHidden(false)
                                onFilter(null)
                                onSelectFolder(null)
                            },
                        ) {
                            Text(stringResource(Res.string.library_show_all))
                        }
                    }
                    // E.g. every book hidden: the way to them must not disappear with the covers.
                    if (uiState.finishedLeftOut > 0) FinishedLink(uiState.finishedLeftOut) { onFilter(ReadingStatus.FINISHED) }
                    if (showHiddenLink) HiddenBooksLink(uiState.hiddenCount) { onShowHidden(true) }
                }
                else -> PullToRefreshBox(
                    // The line above tells about it, and for longer than a pull should stay open.
                    isRefreshing = false,
                    onRefresh = { onRefresh?.invoke() },
                    enabled = onRefresh != null && !selecting,
                ) {
                    LazyVerticalGrid(
                        columns = if (asList) ListColumns else CoverColumns(coverSize),
                        state = gridState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = bottomInset + 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(if (asList) 4.dp else 16.dp),
                    ) {
                        uiState.filter?.let { status ->
                            // The chosen counter hides the other books: said in words, with the way back.
                            item(key = "filter", span = { GridItemSpan(maxLineSpan) }) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(stringResource(statusLabel(status)), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                    TextButton(onClick = { onFilter(null) }) { Text(stringResource(Res.string.library_show_all)) }
                                }
                            }
                        }
                        if (openStack != null) {
                            item(key = "stack", span = { GridItemSpan(maxLineSpan) }) {
                                StackHeader(
                                    openStack,
                                    onRead = { onOpen(openStack.current.id) },
                                    onApart = if (openStack.folderId == null) ({ onTakeApart(openStack) }) else null,
                                )
                            }
                        }
                        items(uiState.items, key = { it.itemKey }) { item ->
                            val placed = if (LocalMotionEnabled.current) Modifier.animateItem() else Modifier
                            if (item is ShelfItem.Stack) {
                                val ids = item.books.map { it.id }
                                val allSelected = selecting && selected.containsAll(ids)
                                val pick = { selected = if (allSelected) selected - ids.toSet() else selected + ids }
                                if (asList) {
                                    ShelfRow(
                                        title = item.name,
                                        detail = item.detail() + " · " + pluralStringResource(Res.plurals.library_stack_books, ids.size, ids.size),
                                        progress = item.current.progress.takeIf { it > 0f && item.current.status != ReadingStatus.FINISHED },
                                        finished = item.finished == ids.size,
                                        difficulty = null,
                                        skill = null,
                                        onOpen = { if (selecting) pick() else openStackOf(item) },
                                        onLongPress = pick,
                                        modifier = placed,
                                        selecting = selecting,
                                        selected = allSelected,
                                        highlighted = highlightedBook in ids,
                                    ) { StackedCover(item, edge = 3.dp, corner = 5.dp) }
                                } else {
                                    StackCard(item, selecting, allSelected, onOpen = { openStackOf(item) }, onSelect = pick, modifier = placed)
                                }
                                return@items
                            }
                            val book = (item as ShelfItem.Single).book
                            if (asList) {
                                ShelfRow(
                                    title = book.title,
                                    detail = book.author,
                                    progress = book.progress.takeIf { it > 0f && book.status != ReadingStatus.FINISHED },
                                    finished = book.status == ReadingStatus.FINISHED,
                                    difficulty = difficulty(book),
                                    skill = uiState.skill,
                                    onOpen = { if (selecting) toggle(book.id) else onOpen(book.id) },
                                    onLongPress = { if (selecting) toggle(book.id) else detailsFor = book.id },
                                    modifier = placed,
                                    opening = book.id == uiState.opening,
                                    selecting = selecting,
                                    selected = book.id in selected,
                                    highlighted = book.id == highlightedBook,
                                ) { Cover(book, corner = 5.dp) }
                            } else BookCard(
                                modifier = placed,
                                book = book,
                                opening = book.id == uiState.opening,
                                selecting = selecting,
                                selected = book.id in selected,
                                highlighted = book.id == highlightedBook,
                                onOpen = { if (selecting) toggle(book.id) else onOpen(book.id) },
                                onLongPress = { if (selecting) toggle(book.id) else detailsFor = book.id },
                                difficulty = difficulty(book),
                                skill = uiState.skill,
                            )
                        }
                        // Whoever has only the first story yet: where more comes from.
                        if (uiState.totalBooks <= FEW_BOOKS && !selecting && uiState.filter == null && uiState.query.isBlank()) {
                            item(key = "free-books", span = { GridItemSpan(maxLineSpan) }) {
                                Box(contentAlignment = Alignment.Center) { OutlinedButton(onClick = onFreeBooks) { Text(stringResource(Res.string.onboarding_free_books)) } }
                            }
                        }
                        if (uiState.finishedLeftOut > 0) {
                            item(key = "finished-books", span = { GridItemSpan(maxLineSpan) }) {
                                FinishedLink(uiState.finishedLeftOut) { onFilter(ReadingStatus.FINISHED) }
                            }
                        }
                        if (showHiddenLink) {
                            item(key = "hidden-books", span = { GridItemSpan(maxLineSpan) }) {
                                HiddenBooksLink(uiState.hiddenCount) { onShowHidden(true) }
                            }
                        }
                    }
                }
            }
        }
    }

    // The book as the library has it now, so the sheet follows its changes (finished, hidden).
    detailsFor?.let { id -> books?.firstOrNull { it.id == id } }?.let { book ->
        val canExportAudiobook by produceState(false, book.id, book.contentHash) { value = audiobookExportable(book) }
        BookSheet(
            book = book,
            onDismiss = { detailsFor = null },
            onOpen = {
                detailsFor = null
                onOpen(book.id)
            },
            onMarkFinished = {
                // The end card follows, then the Undo snackbar, which the sheet would cover.
                detailsFor = null
                onMarkFinished(book.id)
            },
            onResetProgress = { pendingReset = book },
            onSetHidden = {
                // Hiding takes the book off this shelf: the sheet goes with it.
                detailsFor = null
                onSetHidden(book.id, it)
            },
            onRemove = { pendingRemove = book },
            onSaveCopy = { onSaveCopy(book) },
            canExportAudiobook = canExportAudiobook,
            onExportAudiobook = { onExportAudiobook(book) },
            folders = uiState.folders,
            onMoveToFolder = { folderId ->
                onMoveToFolder(book.id, folderId)
                // In another folder's view the book leaves the list, and the sheet with it.
                if (uiState.folderId != null && folderId != uiState.folderId) detailsFor = null
            },
            onCreateFolder = { name, done ->
                onCreateFolder(name, book.id) { result ->
                    if (result is FolderResult.Done && uiState.folderId != null) detailsFor = null
                    done(result)
                }
            },
            onOpenDictionaries = {
                detailsFor = null
                onOpenDictionaries()
            },
            onSelect = {
                detailsFor = null
                selected = setOf(book.id)
            },
        )
    }

    if (creatingFolder) {
        FolderNameDialog(
            title = stringResource(Res.string.folder_new_title),
            initial = "",
            confirm = stringResource(Res.string.folder_create),
            onSave = { name, done -> onCreateFolder(name, null, done) },
            onDismiss = { creatingFolder = false },
        )
    }

    renamingFolder?.let { folder ->
        FolderNameDialog(
            title = stringResource(Res.string.folder_rename),
            initial = folder.name,
            confirm = stringResource(Res.string.action_save),
            onSave = { name, done -> onRenameFolder(folder.id, name, done) },
            onDismiss = { renamingFolder = null },
        )
    }

    deletingFolder?.let { folder ->
        DeleteFolderDialog(folder, onDelete = { onDeleteFolder(folder.id) }, onDismiss = { deletingFolder = null })
    }

    pendingReset?.let { book ->
        AlertDialog(
            onDismissRequest = { pendingReset = null },
            title = { Text(stringResource(Res.string.reset_progress_title, book.title), maxLines = 3, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(stringResource(Res.string.reset_progress_message))
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onResetProgress(book.id)
                        pendingReset = null
                    },
                ) { Text(stringResource(Res.string.action_reset)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingReset = null }) {
                    Text(stringResource(Res.string.action_cancel))
                }
            },
        )
    }

    pendingRemove?.let { book ->
        var deleteStatistics by remember(book.id) { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { pendingRemove = null },
            title = { Text(stringResource(Res.string.remove_book_title, book.title), maxLines = 3, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(stringResource(Res.string.remove_book_message))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp)
                            .heightIn(min = 48.dp)
                            .toggleable(deleteStatistics, role = Role.Checkbox) { deleteStatistics = it },
                    ) {
                        Checkbox(checked = deleteStatistics, onCheckedChange = null)
                        Text(
                            stringResource(Res.string.remove_book_statistics),
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRemove(book.id, deleteStatistics)
                        pendingRemove = null
                        // Removing deletes the book's files: no undo, a confirmation only.
                        if (removedMessage != null) scope.launch { snackbarHostState.showSnackbar(removedMessage) }
                        detailsFor = null
                        selected = emptySet()
                    },
                ) { Text(stringResource(Res.string.action_remove)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingRemove = null }) {
                    Text(stringResource(Res.string.action_cancel))
                }
            },
        )
    }

    pendingRemoveMany?.let { ids ->
        var deleteStatistics by remember(ids) { mutableStateOf(false) }
        val count = ids.size
        val removedBooks = pluralStringResource(Res.plurals.books_removed, count, count)
        AlertDialog(
            onDismissRequest = { pendingRemoveMany = null },
            title = { Text(pluralStringResource(Res.plurals.remove_books_title, count, count)) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(stringResource(Res.string.remove_books_message))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp)
                            .heightIn(min = 48.dp)
                            .toggleable(deleteStatistics, role = Role.Checkbox) { deleteStatistics = it },
                    ) {
                        Checkbox(checked = deleteStatistics, onCheckedChange = null)
                        Text(
                            stringResource(Res.string.remove_books_statistics),
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRemoveBooks(ids, deleteStatistics)
                        pendingRemoveMany = null
                        selected = emptySet()
                        // As for one book: the files are deleted, so no undo, a confirmation only.
                        scope.launch { snackbarHostState.showSnackbar(removedBooks) }
                    },
                ) { Text(stringResource(Res.string.action_remove)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingRemoveMany = null }) {
                    Text(stringResource(Res.string.action_cancel))
                }
            },
        )
    }

    if (pickingFolderForSelection) {
        val chosen = books.orEmpty().filter { it.id in selected }.map { it.folderId }.distinct()
        FolderPickerDialog(
            folders = uiState.folders,
            // Books in different folders: none of the choices is checked.
            chosen = if (chosen.size == 1) chosen.single() else MIXED_FOLDERS,
            onPick = { folderId ->
                pickingFolderForSelection = false
                onMoveBooksToFolder(selected, folderId)
                selected = emptySet()
            },
            onNew = {
                pickingFolderForSelection = false
                namingFolderForSelection = true
            },
            onDismiss = { pickingFolderForSelection = false },
        )
    }

    if (namingFolderForSelection) {
        FolderNameDialog(
            title = stringResource(Res.string.folder_new_title),
            initial = "",
            confirm = stringResource(Res.string.folder_create),
            onSave = { name, done ->
                val ids = selected
                onCreateFolderFor(name, ids) { result ->
                    if (result is FolderResult.Done) selected = emptySet()
                    done(result)
                }
            },
            onDismiss = { namingFolderForSelection = false },
        )
    }
}

/** What the grid knows an item by. */
private val ShelfItem.itemKey: Any
    get() = when (this) {
        is ShelfItem.Single -> book.id
        is ShelfItem.Stack -> key
    }

/** Saves the selected book ids across rotation. */
private val SelectionSaver = Saver<Set<Long>, LongArray>(save = { it.toLongArray() }, restore = { it.toSet() })

/** At least two, three or four covers of a size side by side, even with a large display size; more where they fit. */
internal data class CoverColumns(private val size: CoverSize) : GridCells {
    override fun Density.calculateCrossAxisCellSizes(availableSize: Int, spacing: Int): List<Int> {
        // A window or tablet has the room for covers whose titles can be read.
        val least = (if (availableSize.toDp() >= WIDE_SHELF) COVER_WIDE_WIDTH else COVER_MIN_WIDTH) * size.scale
        val count = maxOf(size.fewest, (availableSize + spacing) / (least.roundToPx() + spacing))
        return with(GridCells.Fixed(count)) { calculateCrossAxisCellSizes(availableSize, spacing) }
    }
}

private val CoverSize.fewest: Int
    get() = when (this) {
        CoverSize.SMALL -> 4
        CoverSize.MEDIUM -> 3
        CoverSize.LARGE -> 2
    }

private val CoverSize.scale: Float
    get() = when (this) {
        CoverSize.SMALL -> 0.8f
        CoverSize.MEDIUM -> 1f
        CoverSize.LARGE -> 1.55f
    }

private val COVER_MIN_WIDTH = 96.dp
private val COVER_WIDE_WIDTH = 128.dp
private val WIDE_SHELF = 700.dp

/** How long a book that "Show" brought into view stays marked. */
private const val HIGHLIGHT_MS = 2_500L

/** Up to so many books the shelf says where free ones are. */
private const val FEW_BOOKS = 2
