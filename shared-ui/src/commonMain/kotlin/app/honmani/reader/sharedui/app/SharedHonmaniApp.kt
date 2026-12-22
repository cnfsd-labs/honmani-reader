package app.honmani.reader.sharedui.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.honmani.reader.data.ai.AiSentenceContext
import app.honmani.reader.data.library.BookEntity
import app.honmani.reader.data.library.BookFormat
import app.honmani.reader.data.library.BookImporter
import app.honmani.reader.data.library.BookText
import app.honmani.reader.data.library.SearchHit
import app.honmani.reader.data.manga.MangaArchive
import app.honmani.reader.data.ocr.computeSha256
import app.honmani.reader.data.ocr.openPdfPageSource
import app.honmani.reader.data.sync.EpubPositions
import app.honmani.reader.data.words.LookupOrigin
import app.honmani.reader.platform.HonmaniLog
import app.honmani.reader.sharedui.library.LibraryShelf
import app.honmani.reader.sharedui.library.PendingPdfOcr
import app.honmani.reader.sharedui.library.SharedLibraryScreen
import app.honmani.reader.sharedui.platform.BackHandlers
import app.honmani.reader.sharedui.platform.HonmaniContainer
import app.honmani.reader.sharedui.platform.LayoutMode
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.LocalLayoutMode
import app.honmani.reader.sharedui.platform.LocalPlatformActions
import app.honmani.reader.sharedui.platform.MangaLookupRequest
import app.honmani.reader.sharedui.platform.PlatformActions
import app.honmani.reader.sharedui.platform.PlatformBackHandler
import app.honmani.reader.sharedui.platform.ReaderSlot
import app.honmani.reader.ui.progress.ProgressTab
import app.honmani.reader.sharedui.reader.LookupRequest
import app.honmani.reader.sharedui.reader.SharedLookupPanel
import app.honmani.reader.sharedui.reader.SharedLookupPanelForManga
import app.honmani.reader.sharedui.reader.SharedReaderSettingsSheet
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_back
import app.honmani.reader.sharedui.resources.ic_book_file
import app.honmani.reader.sharedui.resources.ic_reading
import app.honmani.reader.sharedui.resources.ic_tune
import app.honmani.reader.sharedui.resources.nav_library
import app.honmani.reader.sharedui.resources.nav_progress
import app.honmani.reader.sharedui.resources.nav_settings
import app.honmani.reader.sharedui.resources.nav_words
import app.honmani.reader.sharedui.review.SharedReviewScreen
import app.honmani.reader.sharedui.settings.SharedSettingsScreen
import app.honmani.reader.ui.theme.HonmaniTheme
import app.honmani.reader.ui.theme.MotionSpinner
import app.honmani.reader.ui.theme.ja
import app.honmani.reader.sharedui.words.SharedWordsScreen
import app.honmani.reader.ui.reader.BridgeMessage
import app.honmani.reader.ui.reader.CLEAR_HIGHLIGHT_MESSAGE
import app.honmani.reader.ui.reader.MARKS_RESET_MESSAGE
import app.honmani.reader.ui.reader.TapLookup
import app.honmani.reader.ui.reader.highlightMessage
import app.honmani.reader.ui.reader.highlightsMessage
import app.honmani.reader.ui.reader.marksReply
import app.honmani.reader.ui.reader.parseAiSentenceContext
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** ttu's book list. */
private const val TTU_LIBRARY_PATH = "/manage"

private enum class AppTab {
    LIBRARY,
    WORDS,
    PROGRESS,
    SETTINGS,
}

/** A page asking for something of book [ttuId]; each request is a new one, also for the same book. */
private class PageRequest(val ttuId: Long)

private sealed interface MangaRoute {
    data class Series(val seriesId: String) : MangaRoute
    data class Viewer(val seriesId: String, val chapterKey: String) : MangaRoute
}

/**
 * Root adaptive Compose Multiplatform application shell shared by Android and Windows Desktop.
 *
 * Uses `NavigationRail` on [LayoutMode.Expanded] (`>= 700.dp` or desktop) and a 4-tab
 * `NavigationBar` on [LayoutMode.Compact]. Guarantees airspace safety for native WebView2 by
 * passing `visible = (openEpub != null && !readerSettingsOpen && !inBookSearchOpen && mangaRoute == null && !reviewOpen)`
 * into [readerSlot].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SharedHonmaniApp(
    container: HonmaniContainer,
    actions: PlatformActions,
    readerSlot: ReaderSlot,
    mangaShelfSlot: @Composable (onOpenSeries: (String) -> Unit, onOpenChapter: (seriesId: String, chapterKey: String) -> Unit) -> Unit,
    mangaSeriesSlot: @Composable (seriesId: String, onBack: () -> Unit, onOpenChapter: (seriesId: String, chapterKey: String) -> Unit) -> Unit,
    mangaViewerSlot: @Composable (
        seriesId: String,
        chapterKey: String,
        onBack: () -> Unit,
        lookupSlot: @Composable (MangaLookupRequest, () -> Unit) -> Unit,
        onOpenChapter: (seriesId: String, chapterKey: String) -> Unit,
    ) -> Unit,
    droppedFiles: Flow<List<File>> = emptyFlow(),
    messages: Flow<String> = emptyFlow(),
) {
    val accent by container.appearanceSettings.accent.collectAsState()
    val customHue by container.appearanceSettings.customHue.collectAsState()
    val eInk by container.appearanceSettings.eInk.collectAsState()
    val animations by container.appearanceSettings.animations.collectAsState()

    HonmaniTheme(
        accent = accent,
        customHue = customHue,
        eInk = eInk,
        animations = animations,
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val layoutMode = if (maxWidth >= 700.dp || actions.isDesktop) {
                LayoutMode.Expanded
            } else {
                LayoutMode.Compact
            }

            CompositionLocalProvider(
                LocalHonmaniContainer provides container,
                LocalPlatformActions provides actions,
                LocalLayoutMode provides layoutMode,
            ) {
                SharedHonmaniShell(
                    container = container,
                    readerSlot = readerSlot,
                    mangaShelfSlot = mangaShelfSlot,
                    mangaSeriesSlot = mangaSeriesSlot,
                    mangaViewerSlot = mangaViewerSlot,
                    droppedFiles = droppedFiles,
                    messages = messages,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SharedHonmaniShell(
    container: HonmaniContainer,
    readerSlot: ReaderSlot,
    mangaShelfSlot: @Composable (onOpenSeries: (String) -> Unit, onOpenChapter: (seriesId: String, chapterKey: String) -> Unit) -> Unit,
    mangaSeriesSlot: @Composable (seriesId: String, onBack: () -> Unit, onOpenChapter: (seriesId: String, chapterKey: String) -> Unit) -> Unit,
    mangaViewerSlot: @Composable (
        seriesId: String,
        chapterKey: String,
        onBack: () -> Unit,
        lookupSlot: @Composable (MangaLookupRequest, () -> Unit) -> Unit,
        onOpenChapter: (seriesId: String, chapterKey: String) -> Unit,
    ) -> Unit,
    droppedFiles: Flow<List<File>>,
    messages: Flow<String>,
) {
    val layoutMode = LocalLayoutMode.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var selectedTab by rememberSaveable { mutableStateOf(AppTab.LIBRARY) }
    var openEpub by remember { mutableStateOf<BookEntity?>(null) }
    var readerSettingsOpen by rememberSaveable { mutableStateOf(false) }
    var inBookSearchOpen by rememberSaveable { mutableStateOf(false) }
    var reviewOpen by rememberSaveable { mutableStateOf(false) }
    var mangaRoute by remember { mutableStateOf<MangaRoute?>(null) }
    // The tap [activeLookup] came from, for marking the word on the page.
    var lookupTap by remember { mutableStateOf<TapLookup?>(null) }
    var activeLookup by remember { mutableStateOf<LookupRequest?>(null) }
    var pendingPdf by remember { mutableStateOf<PendingPdfOcr?>(null) }
    var libraryShelf by rememberSaveable { mutableStateOf(LibraryShelf.BOOKS) }
    val pageMessages = remember { MutableSharedFlow<String>(extraBufferCapacity = 64) }
    // Bumped at every reset of the word marks: the page has forgotten what it asked before.
    val marksGeneration = remember { AtomicInteger() }
    val markColor = "#%06X".format(MaterialTheme.colorScheme.primary.toArgb() and 0xFFFFFF)
    var highlightsRequest by remember { mutableStateOf<PageRequest?>(null) }
    var openJob by remember { mutableStateOf<Job?>(null) }
    var evalJs by remember { mutableStateOf<(suspend (String) -> String?)?>(null) }
    var awaitReaderShown by remember { mutableStateOf<(suspend () -> Unit)?>(null) }

    val readerVisible = openEpub != null &&
        !readerSettingsOpen &&
        !inBookSearchOpen &&
        mangaRoute == null &&
        !reviewOpen

    LaunchedEffect(readerVisible, openEpub?.ttuId) {
        container.readingTracker.setVisible(readerVisible)
        container.readingTracker.setBook(if (readerVisible) openEpub?.ttuId else null)
    }

    LaunchedEffect(activeLookup != null) {
        container.readingTracker.setLookupOpen(activeLookup != null)
        if (activeLookup == null) pageMessages.emit(CLEAR_HIGHLIGHT_MESSAGE)
    }

    // A closed book leaves ttu's reader too: only its book list can take in the next new book.
    var bookWasOpen by remember { mutableStateOf(false) }
    LaunchedEffect(openEpub != null) {
        if (openEpub != null) {
            bookWasOpen = true
        } else if (bookWasOpen) {
            bookWasOpen = false
            container.ttuLibrary.show(TTU_LIBRARY_PATH)
            container.readingTracker.setVisible(false)
            container.saveAutoBackup()
        }
    }

    // Saved highlights: drawn when a page asks for them, again when a sync changes them.
    LaunchedEffect(highlightsRequest) {
        val ttuId = highlightsRequest?.ttuId ?: return@LaunchedEffect
        val (book, sections) = withContext(Dispatchers.IO) {
            val book = container.bookDao.findByTtuId(ttuId)?.takeIf { it.format == BookFormat.EPUB }
            book to book?.let { EpubPositions.sectionStarts(container.bookImporter.bookFile(it)) }
        }
        if (book == null || sections == null) return@LaunchedEffect
        container.highlightDao.observe(book.contentHash).collect { highlights ->
            pageMessages.emit(highlightsMessage(ttuId, sections, highlights))
        }
    }

    // Marked words follow lookups, "Known" and reviews while a book is open.
    LaunchedEffect(openEpub != null) {
        if (openEpub == null) return@LaunchedEffect
        combine(
            container.wordKnowledge.map { listOf(it.learning, it.learningForms, it.known, it.ignored) },
            container.reviewRepository.observeDueToday(container.reviewSettings.reviewsPerDay).map { due -> due.mapTo(HashSet()) { it.expression } },
            container.ankiSettings.sentenceEnds,
        ) { words, due, ends -> Triple(words, due, ends) }
            .distinctUntilChanged()
            .drop(1)
            .collect {
                marksGeneration.incrementAndGet()
                pageMessages.emit(MARKS_RESET_MESSAGE)
            }
    }

    fun closeBook() {
        openJob?.cancel()
        activeLookup = null
        inBookSearchOpen = false
        openEpub = null
    }

    /** Leaves whatever is open for [shelf], where a dropped file shows up. */
    fun showShelf(shelf: LibraryShelf) {
        closeBook()
        mangaRoute = null
        reviewOpen = false
        readerSettingsOpen = false
        libraryShelf = shelf
        selectedTab = AppTab.LIBRARY
    }

    /** Without waiting for the message to go away again. */
    fun notify(message: String) {
        scope.launch { snackbarHostState.showSnackbar(message) }
    }

    LaunchedEffect(messages) { messages.collect(::notify) }

    // Handle drag-and-drop files (desktop or platform drop targets).
    LaunchedEffect(droppedFiles) {
        droppedFiles.collect { files ->
            for (file in files) {
                if (!file.isFile) continue
                val ext = file.extension.lowercase()
                when (ext) {
                    "epub", "txt" -> {
                        val result = withContext(Dispatchers.IO) {
                            try {
                                file.inputStream().use { stream ->
                                    container.bookImporter.import(stream, file.name)
                                }
                            } catch (_: IOException) {
                                BookImporter.Result.Unreadable
                            }
                        }
                        val msg = when (result) {
                            is BookImporter.Result.Added -> "Added “${result.book.title}”."
                            is BookImporter.Result.AlreadyInLibrary -> "“${result.book.title}” is already in your library."
                            BookImporter.Result.CopyProtected -> "${file.name} is copy-protected (DRM)."
                            BookImporter.Result.TooLarge -> "${file.name} is too large."
                            BookImporter.Result.NoSpace -> "Not enough free storage space."
                            BookImporter.Result.Unsupported,
                            BookImporter.Result.Unreadable,
                            -> "Could not import ${file.name}."
                        }
                        // Out of an open book: its page would cover the message.
                        showShelf(LibraryShelf.BOOKS)
                        notify(msg)
                    }

                    "pdf" -> {
                        val outcome = withContext(Dispatchers.IO) {
                            val hash = try {
                                computeSha256(file)
                            } catch (_: IOException) {
                                return@withContext null to null
                            }
                            val existing = container.bookDao.findByHash(hash)
                            if (existing != null) {
                                return@withContext existing to null
                            }
                            val pageCount = runCatching {
                                openPdfPageSource(file).use { it.metadata.pageCount }
                            }.getOrNull() ?: return@withContext null to null
                            null to PendingPdfOcr(
                                file = file,
                                displayName = file.name,
                                sourceHash = hash,
                                pageCount = pageCount,
                            )
                        }
                        val (duplicate, pending) = outcome
                        when {
                            duplicate != null -> {
                                showShelf(LibraryShelf.BOOKS)
                                notify("“${duplicate.title}” is already in your library.")
                            }
                            pending != null -> {
                                showShelf(LibraryShelf.BOOKS)
                                pendingPdf = pending
                                // One question at a time: the next file waits for the answer.
                                snapshotFlow { pendingPdf }.first { it == null }
                            }
                            else -> {
                                showShelf(LibraryShelf.BOOKS)
                                notify("Could not read PDF ${file.name}.")
                            }
                        }
                    }

                    "cbz" -> {
                        val imported = withContext(Dispatchers.IO) {
                            runCatching {
                                val destDir = container.booksDir.parentFile ?: container.booksDir
                                val copied = file.inputStream().use { stream ->
                                    MangaArchive.importStandaloneCbz(stream, file.name, destDir)
                                }
                                val (comicInfo, pageCount) = MangaArchive.openArchive(copied).use { src ->
                                    src.readComicInfo() to src.pageCount
                                }
                                val baseTitle = file.nameWithoutExtension.ifBlank { file.name }
                                container.mangaLibraryStore.registerStandaloneImport(
                                    seriesTitle = comicInfo?.series?.takeIf { it.isNotBlank() } ?: baseTitle,
                                    chapterTitle = comicInfo?.title?.takeIf { it.isNotBlank() } ?: baseTitle,
                                    cbzFile = copied,
                                    comicInfo = comicInfo,
                                    pageCount = pageCount,
                                )
                            }.getOrNull()
                        }
                        if (imported != null) {
                            showShelf(LibraryShelf.MANGA)
                            notify("Added “${imported.title}” to Manga.")
                        } else {
                            showShelf(LibraryShelf.MANGA)
                            notify("Could not import ${file.name}.")
                        }
                    }
                }
            }
        }
    }

    val bookOpener = remember(container) { BookOpener(container.bookDao, container.ttuLibrary) }

    fun openBook(book: BookEntity) {
        openJob?.cancel()
        openEpub = book
        activeLookup = null
        inBookSearchOpen = false
        readerSettingsOpen = false
        openJob = scope.launch {
            try {
                openEpub = bookOpener.prepare(book)
                awaitReaderShown?.invoke()
                openEpub?.ttuId?.let { container.ttuLibrary.open(it) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                HonmaniLog.w("Honmani.library", "Opening a book failed", e)
                // Back to the library: the message would be hidden behind the reader.
                openEpub = null
                notify("Could not open “${book.title}”.")
            }
        }
    }

    fun openBookById(id: Long) {
        scope.launch { container.bookDao.find(id)?.let(::openBook) }
    }

    fun handleBridgeMessage(message: BridgeMessage) {
        when (message) {
            is BridgeMessage.Marks -> {
                val generation = marksGeneration.get()
                scope.launch {
                    val stale = { marksGeneration.get() != generation }
                    // A failure answers too, with no marks, so the page stops waiting.
                    val found = try {
                        container.wordMarker.mark(
                            message.blocks.map { it.text },
                            message.mode,
                            message.knownFurigana,
                            message.unknownSentences,
                            message.dueMarks,
                            stale,
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        HonmaniLog.w("Honmani.reader", "Marks for the page failed", e)
                        null
                    }
                    if (!stale()) pageMessages.emit(marksReply(message, found.orEmpty(), markColor))
                }
            }
            is BridgeMessage.Lookup -> {
                val tap = message.tap
                lookupTap = tap
                val current = openEpub
                activeLookup = LookupRequest(
                    text = tap.text,
                    sentence = tap.sentence,
                    sentenceOffset = tap.sentenceOffset,
                    previousSentence = tap.previousSentence,
                    ruby = tap.ruby,
                    bookId = current?.id,
                    bookTitle = current?.title,
                    position = tap.position,
                    origin = LookupOrigin.READER,
                )
            }
            BridgeMessage.Dismiss -> activeLookup = null
            BridgeMessage.Escape -> BackHandlers.back()
            BridgeMessage.Search -> {
                if (openEpub != null) {
                    activeLookup = null
                    inBookSearchOpen = true
                }
            }
            // A click on the page's foot; the menu's other entries are in the bar above the book.
            BridgeMessage.OpenMenu, BridgeMessage.OpenSettings -> {
                activeLookup = null
                readerSettingsOpen = true
            }
            is BridgeMessage.HighlightsRequest -> highlightsRequest = PageRequest(message.bookId)
            BridgeMessage.Activity -> container.readingTracker.onActivity()
            is BridgeMessage.BookShown -> container.readingTracker.setBook(message.id)
            is BridgeMessage.Position -> {
                container.readingTracker.onPage(message.id, message.characters, message.progress)
                scope.launch(Dispatchers.IO) {
                    container.bookDao.setCharactersByTtuId(message.id, message.characters)
                    message.progress?.let { container.bookDao.setProgressByTtuId(message.id, it) }
                }
            }
            else -> Unit
        }
    }

    // Lazily query window.honmaniTapBridge?.getContext(3, 3) ONLY when the user clicks "Explain sentence".
    suspend fun resolveEpubAiContext(fallback: LookupRequest): AiSentenceContext {
        val raw = runCatching {
            evalJs?.invoke("JSON.stringify(window.honmaniTapBridge ? window.honmaniTapBridge.getContext(3, 3) : null)")
        }.getOrNull()
        return raw?.let(::parseAiSentenceContext)?.copy(targetWord = fallback.text)
            ?: AiSentenceContext(
                selectedSentence = fallback.sentence,
                beforeSentences = listOfNotNull(fallback.previousSentence.takeIf { it.isNotBlank() }),
                afterSentences = emptyList(),
                targetWord = fallback.text,
            )
    }

    fun markWord(length: Int) {
        val tap = lookupTap ?: return
        pageMessages.tryEmit(highlightMessage(length, markColor, tap.tapNumber, tap.fromRubyBase))
    }

    PlatformBackHandler(enabled = openEpub != null && readerVisible) {
        if (activeLookup != null) {
            activeLookup = null
        } else {
            closeBook()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // 1. Airspace-safe embedded reader surface. Always mounted so TtuLibrary stays attached,
        //    but hidden via `visible = readerVisible` whenever any Compose screen/overlay is shown.
        Column(modifier = Modifier.fillMaxSize()) {
            if (readerVisible) {
                TopAppBar(
                    title = {
                        Text(
                            text = openEpub?.title.orEmpty(),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleMedium.ja(),
                        )
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = ::closeBook,
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(Res.string.action_back),
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = {
                                activeLookup = null
                                inBookSearchOpen = true
                            },
                        ) {
                            Icon(Icons.Default.Search, contentDescription = "Search in book")
                        }
                        IconButton(
                            onClick = {
                                activeLookup = null
                                readerSettingsOpen = true
                            },
                        ) {
                            Icon(
                                painter = painterResource(Res.drawable.ic_tune),
                                contentDescription = "Reader settings",
                            )
                        }
                    },
                )
            }

            if (layoutMode == LayoutMode.Expanded) {
                Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        readerSlot(
                            readerVisible,
                            Modifier.fillMaxSize(),
                            ::handleBridgeMessage,
                            { fn -> evalJs = fn },
                            { fn -> awaitReaderShown = fn },
                            pageMessages,
                        )
                    }
                    val lookup = activeLookup
                    if (readerVisible && lookup != null) {
                        SharedLookupPanel(
                            request = lookup,
                            onClose = { activeLookup = null },
                            resolveAiContext = { resolveEpubAiContext(lookup) },
                            onWordFound = ::markWord,
                        )
                    }
                }
            } else {
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    readerSlot(
                        readerVisible,
                        Modifier.fillMaxSize(),
                        ::handleBridgeMessage,
                        { fn -> evalJs = fn },
                        { fn -> awaitReaderShown = fn },
                        pageMessages,
                    )
                    val lookup = activeLookup
                    if (readerVisible && lookup != null) {
                        Box(modifier = Modifier.align(Alignment.BottomCenter)) {
                            SharedLookupPanel(
                                request = lookup,
                                onClose = { activeLookup = null },
                                resolveAiContext = { resolveEpubAiContext(lookup) },
                            onWordFound = ::markWord,
                            )
                        }
                    }
                }
            }
        }

        // 2. Compose overlays and main navigation shell (only visible when readerVisible == false).
        if (!readerVisible) {
            Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                when {
                    readerSettingsOpen -> {
                        SharedReaderSettingsSheet(onClose = { readerSettingsOpen = false })
                    }

                    inBookSearchOpen && openEpub != null -> {
                        InBookSearchOverlay(
                            book = openEpub!!,
                            onClose = { inBookSearchOpen = false },
                            onSelectHit = { hit, total ->
                                val ttuId = openEpub?.ttuId
                                inBookSearchOpen = false
                                if (ttuId != null) {
                                    scope.launch {
                                        val progress = if (total > 0) hit.characters.toDouble() / total.toDouble() else 0.0
                                        runCatching {
                                            container.ttuLibrary.openHit(
                                                ttuId = ttuId,
                                                characters = hit.characters.toLong(),
                                                progress = progress,
                                                before = hit.hint,
                                                match = hit.match,
                                            )
                                        }
                                    }
                                }
                            },
                        )
                    }

                    reviewOpen -> {
                        SharedReviewScreen(onClose = { reviewOpen = false })
                    }

                    mangaRoute is MangaRoute.Viewer -> {
                        val route = mangaRoute as MangaRoute.Viewer
                        mangaViewerSlot(
                            route.seriesId,
                            route.chapterKey,
                            { mangaRoute = MangaRoute.Series(route.seriesId) },
                            { req, onDismiss -> SharedLookupPanelForManga(request = req, onClose = onDismiss) },
                            { sid, chKey -> mangaRoute = MangaRoute.Viewer(sid, chKey) },
                        )
                    }

                    mangaRoute is MangaRoute.Series -> {
                        val route = mangaRoute as MangaRoute.Series
                        mangaSeriesSlot(
                            route.seriesId,
                            { mangaRoute = null },
                            { sid, chKey -> mangaRoute = MangaRoute.Viewer(sid, chKey) },
                        )
                    }

                    else -> {
                        val tabContent: @Composable (Modifier) -> Unit = { contentModifier ->
                            Box(modifier = contentModifier) {
                                when (selectedTab) {
                                    AppTab.LIBRARY -> SharedLibraryScreen(
                                        onOpenBook = ::openBook,
                                        shelf = libraryShelf,
                                        onShelfChange = { libraryShelf = it },
                                        pendingPdf = pendingPdf,
                                        onPendingPdfChange = { pendingPdf = it },
                                        mangaShelfContent = {
                                            mangaShelfSlot(
                                                { seriesId -> mangaRoute = MangaRoute.Series(seriesId) },
                                                { seriesId, chapterKey ->
                                                    mangaRoute = MangaRoute.Viewer(seriesId, chapterKey)
                                                },
                                            )
                                        },
                                    )
                                    AppTab.WORDS -> SharedWordsScreen(onStartReview = { reviewOpen = true })
                                    AppTab.PROGRESS -> ProgressTab(
                                        bottomBar = {},
                                        onOpenBook = { id -> openBookById(id) },
                                        onOpenLibrary = { selectedTab = AppTab.LIBRARY },
                                    )
                                    AppTab.SETTINGS -> SharedSettingsScreen(
                                        onOpenReaderSettings = { readerSettingsOpen = true },
                                    )
                                }
                            }
                        }

                        if (layoutMode == LayoutMode.Expanded) {
                            Row(modifier = Modifier.fillMaxSize()) {
                                NavigationRail {
                                    AppTab.entries.forEach { tab ->
                                        NavigationRailItem(
                                            selected = selectedTab == tab,
                                            onClick = { selectedTab = tab },
                                            icon = { TabIcon(tab) },
                                            label = { Text(tabLabel(tab)) },
                                        )
                                    }
                                }
                                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                    tabContent(Modifier.fillMaxSize())
                                }
                            }
                        } else {
                            Scaffold(
                                bottomBar = {
                                    NavigationBar {
                                        AppTab.entries.forEach { tab ->
                                            NavigationBarItem(
                                                selected = selectedTab == tab,
                                                onClick = { selectedTab = tab },
                                                icon = { TabIcon(tab) },
                                                label = { Text(tabLabel(tab)) },
                                            )
                                        }
                                    }
                                },
                            ) { padding ->
                                tabContent(Modifier.fillMaxSize().padding(padding))
                            }
                        }
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
        )
    }
}

@Composable
private fun TabIcon(tab: AppTab) {
    when (tab) {
        AppTab.LIBRARY -> Icon(painterResource(Res.drawable.ic_book_file), contentDescription = null)
        AppTab.WORDS -> Icon(Icons.AutoMirrored.Filled.List, contentDescription = null)
        AppTab.PROGRESS -> Icon(painterResource(Res.drawable.ic_reading), contentDescription = null)
        AppTab.SETTINGS -> Icon(Icons.Default.Settings, contentDescription = null)
    }
}

@Composable
private fun tabLabel(tab: AppTab): String = when (tab) {
    AppTab.LIBRARY -> stringResource(Res.string.nav_library)
    AppTab.WORDS -> stringResource(Res.string.nav_words)
    AppTab.PROGRESS -> stringResource(Res.string.nav_progress)
    AppTab.SETTINGS -> stringResource(Res.string.nav_settings)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InBookSearchOverlay(
    book: BookEntity,
    onClose: () -> Unit,
    onSelectHit: (SearchHit, Int) -> Unit,
) {
    val container = LocalHonmaniContainer.current
    PlatformBackHandler(enabled = true, onBack = onClose)

    var query by rememberSaveable { mutableStateOf("") }
    var bookText by remember(book.ttuId) { mutableStateOf<BookText?>(null) }
    var loading by remember(book.ttuId) { mutableStateOf(true) }

    LaunchedEffect(book.ttuId) {
        loading = true
        val ttuId = book.ttuId
        bookText = if (ttuId != null) {
            withContext(Dispatchers.IO) { runCatching { container.searchableBook(ttuId) }.getOrNull() }
        } else {
            null
        }
        loading = false
    }

    val results = remember(bookText, query) {
        val text = bookText
        if (text == null || query.isBlank()) null else text.find(query)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Search in ${book.title}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                singleLine = true,
                placeholder = { Text("Search text in book…") },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear")
                        }
                    }
                },
            )

            when {
                loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        MotionSpinner()
                    }
                }
                bookText == null -> {
                    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = "Book text is not available for searching.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                results == null -> {
                    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = "Type a word or phrase to search this book.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                results.hits.isEmpty() -> {
                    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = "No matches found.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 16.dp),
                    ) {
                        items(results.hits) { hit ->
                            ListItem(
                                headlineContent = {
                                    Text(
                                        text = "${hit.before}${hit.match}${hit.after}",
                                        style = MaterialTheme.typography.bodyMedium.ja(),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                supportingContent = { Text("${hit.percent}%") },
                                modifier = Modifier.clickable {
                                    onSelectHit(hit, bookText?.total ?: 0)
                                },
                            )
                            HorizontalDivider()
                        }
                    }
                }
            }
        }
    }
}
