package app.honmani.reader.sharedui.app

import androidx.compose.ui.graphics.Color
import app.honmani.reader.sharedui.reader.LocalPageCovered
import app.honmani.reader.ui.anki.rememberCardAccess
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.Scaffold
import app.honmani.reader.ui.MessageHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import app.honmani.reader.audio.UiSound
import app.honmani.reader.data.ai.AiSentenceContext
import app.honmani.reader.data.library.BookEntity
import app.honmani.reader.data.library.BookText
import app.honmani.reader.data.library.WayBack
import app.honmani.reader.data.review.NewWords
import app.honmani.reader.data.review.ReviewWord
import app.honmani.reader.data.words.LookupOrigin
import app.honmani.reader.data.words.MangaPlace
import app.honmani.reader.platform.HonmaniLog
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
import app.honmani.reader.sharedui.reader.LocalOpenDictionaries
import app.honmani.reader.sharedui.reader.LookupRequest
import app.honmani.reader.sharedui.reader.SharedLookupPanel
import app.honmani.reader.sharedui.reader.SharedLookupPanelForManga
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_back
import app.honmani.reader.sharedui.resources.book_places_open
import app.honmani.reader.sharedui.resources.ic_bookmark
import app.honmani.reader.sharedui.resources.ic_tune
import app.honmani.reader.sharedui.resources.reader_jump_back
import app.honmani.reader.sharedui.resources.reader_menu_search
import app.honmani.reader.sharedui.resources.reader_menu_settings
import app.honmani.reader.ui.HomeNavigationBar
import app.honmani.reader.ui.HomeNavigationRail
import app.honmani.reader.ui.HomeTab
import app.honmani.reader.ui.anki.AnkiProblemDialog
import app.honmani.reader.ui.anki.RecordingsOffer
import app.honmani.reader.ui.library.AddBookStart
import app.honmani.reader.ui.library.LibraryScreen
import app.honmani.reader.ui.library.LibraryViewModel
import app.honmani.reader.ui.library.ReaderStage
import app.honmani.reader.ui.library.SyncQuestionDialog
import app.honmani.reader.ui.library.readNext
import app.honmani.reader.ui.lookup.LookupScreen
import app.honmani.reader.ui.onboarding.OnboardingScreen
import app.honmani.reader.ui.progress.ProgressTab
import app.honmani.reader.ui.reader.BookOccurrences
import app.honmani.reader.ui.reader.BookSearchScreen
import app.honmani.reader.ui.reader.BridgeMessage
import app.honmani.reader.ui.reader.CLEAR_HIGHLIGHT_MESSAGE
import app.honmani.reader.ui.reader.LocalBookOccurrences
import app.honmani.reader.ui.reader.LocalExampleSentences
import app.honmani.reader.ui.reader.MARKS_RESET_MESSAGE
import app.honmani.reader.ui.reader.PictureViewer
import app.honmani.reader.ui.reader.TapLookup
import app.honmani.reader.ui.reader.TtuLibraryException
import app.honmani.reader.ui.reader.WholeWord
import app.honmani.reader.ui.reader.highlightMessage
import app.honmani.reader.ui.reader.highlightsMessage
import app.honmani.reader.ui.reader.marksReply
import app.honmani.reader.ui.reader.parseAiSentenceContext
import app.honmani.reader.ui.review.ReadNext
import app.honmani.reader.ui.review.ReviewScopeChoice
import app.honmani.reader.ui.review.ReviewScreen
import app.honmani.reader.ui.review.ReviewViewModel
import app.honmani.reader.ui.settings.ReaderSettingsScreen
import app.honmani.reader.ui.settings.SettingsScreen
import app.honmani.reader.ui.theme.HonmaniAppTheme
import app.honmani.reader.ui.theme.LocalBookColors
import app.honmani.reader.ui.theme.ReadingEffect
import app.honmani.reader.ui.theme.ja
import app.honmani.reader.ui.words.OpenablePlaces
import app.honmani.reader.ui.words.WordPlace
import app.honmani.reader.ui.words.WordsScreen
import java.io.File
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

/** Where the reader was in book [ttuId] before a jump. */

/** A page asking for something of book [ttuId]; each request is a new one, also for the same book. */
private class PageRequest(val ttuId: Long)

private sealed interface MangaRoute {
    data class Series(val seriesId: String) : MangaRoute
    data class Viewer(val seriesId: String, val chapterKey: String, val page: Int? = null) : MangaRoute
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
    mangaSeriesSlot: @Composable (seriesId: String, onBack: () -> Unit, onOpenChapter: (seriesId: String, chapterKey: String) -> Unit) -> Unit,
    mangaViewerSlot: @Composable (
        seriesId: String,
        chapterKey: String,
        onBack: () -> Unit,
        lookupSlot: @Composable (MangaLookupRequest, () -> Unit) -> Unit,
        onOpenChapter: (seriesId: String, chapterKey: String) -> Unit,
        atPage: Int?,
    ) -> Unit,
    droppedFiles: Flow<List<File>> = emptyFlow(),
    messages: Flow<String> = emptyFlow(),
    /** A word to look up over what is on screen; cleared when the lookup closes. */
    dictionaryRequest: MutableState<DictionaryRequest?> = mutableStateOf(null),
) {
    HonmaniAppTheme(container) {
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
                LocalExampleSentences provides container.exampleSentences,
                LocalPageCovered provides remember { mutableStateOf(false) },
            ) {
                SharedHonmaniShell(
                    container = container,
                    readerSlot = readerSlot,
                    mangaSeriesSlot = mangaSeriesSlot,
                    mangaViewerSlot = mangaViewerSlot,
                    droppedFiles = droppedFiles,
                    messages = messages,
                    dictionaryRequest = dictionaryRequest,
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
    mangaSeriesSlot: @Composable (seriesId: String, onBack: () -> Unit, onOpenChapter: (seriesId: String, chapterKey: String) -> Unit) -> Unit,
    mangaViewerSlot: @Composable (
        seriesId: String,
        chapterKey: String,
        onBack: () -> Unit,
        lookupSlot: @Composable (MangaLookupRequest, () -> Unit) -> Unit,
        onOpenChapter: (seriesId: String, chapterKey: String) -> Unit,
        atPage: Int?,
    ) -> Unit,
    droppedFiles: Flow<List<File>>,
    messages: Flow<String>,
    dictionaryRequest: MutableState<DictionaryRequest?>,
) {
    val layoutMode = LocalLayoutMode.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var selectedTab by rememberSaveable { mutableStateOf(HomeTab.LIBRARY) }
    var openEpub by remember { mutableStateOf<BookEntity?>(null) }
    var readerSettingsOpen by rememberSaveable { mutableStateOf(false) }
    var inBookSearchOpen by rememberSaveable { mutableStateOf(false) }
    // The word of the lookup panel the search begins with; empty when opened by itself.
    var inBookSearchFor by remember { mutableStateOf("") }
    var reviewOpen by rememberSaveable { mutableStateOf(false) }
    var dictionariesShown by rememberSaveable { mutableStateOf(false) }
    var ankiSettingsShown by rememberSaveable { mutableStateOf(false) }
    // The words due and the books, for the Words tab and its badge.
    var wordsTaps by remember { mutableIntStateOf(0) }
    var progressTaps by remember { mutableIntStateOf(0) }
    var settingsTaps by remember { mutableIntStateOf(0) }
    val books by remember(container) { container.bookDao.observeAll() }.collectAsState(null)
    val library: LibraryViewModel = viewModel(factory = LibraryViewModel.factory(container))
    val libraryState by library.uiState.collectAsStateWithLifecycle()
    val readNext = libraryState.readNext()
    val syncQuestion by library.syncQuestion.collectAsStateWithLifecycle()
    var libraryTaps by remember { mutableIntStateOf(0) }
    // Where the next book opens, if not where it was left: its id and the place in characters.
    var openAt by remember { mutableStateOf<Pair<Long, Long>?>(null) }
    val dueToday by remember(container) { container.reviewRepository.observeDueToday(container.reviewSettings.reviewsPerDay) }
        .collectAsState(emptyList())
    val mangaLibrary by container.mangaLibraryStore.state.collectAsState()
    val openable = remember(books, mangaLibrary) {
        OpenablePlaces(books.orEmpty().mapTo(HashSet()) { it.id }, OpenablePlaces.mangaChapters(mangaLibrary))
    }
    var mangaRoute by remember { mutableStateOf<MangaRoute?>(null) }
    // Back from the book or manga of a review card: the review goes on where it was, unless the look became reading.
    var reviewWaitsSince by remember { mutableStateOf<Long?>(null) }
    val atHome = openEpub == null && mangaRoute == null
    LaunchedEffect(atHome) {
        val since = reviewWaitsSince
        if (atHome && since != null) {
            reviewWaitsSince = null
            if (System.currentTimeMillis() - since < ReviewViewModel.WAIT_FOR_BOOK_MS) reviewOpen = true
        }
    }
    // The tap [activeLookup] came from, for marking the word on the page.
    var lookupTap by remember { mutableStateOf<TapLookup?>(null) }
    val wholeWord = remember { WholeWord({ sentence, index -> container.wordMarker.wordStart(sentence, index) }, { text, ruby -> container.dictionaryLookup.lookup(text, ruby) }) }
    var wordJob by remember { mutableStateOf<Job?>(null) }
    var activeLookup by remember { mutableStateOf<LookupRequest?>(null) }
    val pageMessages = remember { MutableSharedFlow<String>(extraBufferCapacity = 64) }
    // Bumped at every reset of the word marks: the page has forgotten what it asked before.
    val marksGeneration = remember { AtomicInteger() }
    val markColor = "#%06X".format(LocalBookColors.current.primary.toArgb() and 0xFFFFFF)
    val highlights = remember(container) {
        HighlightEditor(container.highlightDao, container.highlightSettings, scope) { container.uiSounds.play(UiSound.MARK) }
    }
    // A picture of the open book, enlarged.
    var picture by remember { mutableStateOf<ByteArray?>(null) }
    var highlightsRequest by remember { mutableStateOf<PageRequest?>(null) }
    // The page of bookmarks and highlights, with the place the reader was at (null: unknown) when it opened.
    var placesOpen by remember { mutableStateOf(false) }
    var placesHere by remember { mutableStateOf<Long?>(null) }
    /** Where the page is, as ttu last saved it. */
    var pageAt by remember { mutableStateOf<Pair<Long, Long>?>(null) }
    val lastJump by container.wayBack.place.collectAsState()
    var evalJs by remember { mutableStateOf<(suspend (String) -> String?)?>(null) }
    var awaitReaderShown by remember { mutableStateOf<(suspend () -> Unit)?>(null) }

    val recordingsOffered by container.offerRecordings.collectAsStateWithLifecycle()
    var askingCardStyle by remember { mutableStateOf(false) }
    val cardAccess = rememberCardAccess(onAsking = { askingCardStyle = it })
    // The page is a window of its own above everything drawn here, so it hides while a dialog or a lookup covers it.
    val panelCovers = LocalPageCovered.current
    val pageCovered = panelCovers?.value == true || recordingsOffered || askingCardStyle || dictionaryRequest.value != null || LocalPlatformActions.current.ankiProblem.value != null
    val readerVisible = openEpub != null &&
        !readerSettingsOpen &&
        syncQuestion == null &&
        !inBookSearchOpen &&
        !placesOpen &&
        picture == null &&
        mangaRoute == null &&
        !reviewOpen

    ReadingEffect(container, manga = if (mangaRoute != null) true else if (openEpub != null) false else null)
    LaunchedEffect(readerVisible, openEpub?.ttuId) {
        container.readingTracker.setVisible(readerVisible)
        container.readingTracker.setBook(if (readerVisible) openEpub?.ttuId else null)
    }

    val countDuringLookup by container.readingTimeSettings.countDuringLookup.collectAsStateWithLifecycle()
    LaunchedEffect(countDuringLookup) { container.readingTracker.setCountLookupTime(countDuringLookup) }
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
            container.ttuLibrary.flushBook()
            // The page may be reloading for a jump or a setting: it goes to the list once it is there.
            launch { container.ttuLibrary.showWhenReady(TTU_LIBRARY_PATH) }
            container.readingTracker.setVisible(false)
            // The position reached goes to the sync server now.
            container.progressSync.flush()
            library.bookClosed()
            container.saveAutoBackup()
        }
    }

    // Saved highlights: drawn when a page asks for them, again when a sync changes them.
    LaunchedEffect(highlightsRequest) {
        highlights.page = null
        val ttuId = highlightsRequest?.ttuId ?: return@LaunchedEffect
        val (book, sections) = withContext(Dispatchers.IO) {
            val book = container.bookDao.findByTtuId(ttuId)
            book to book?.let { container.sectionStarts(it) }
        }
        if (book == null || sections == null) return@LaunchedEffect
        container.highlightDao.observe(book.contentHash).collect { saved ->
            highlights.page = PageHighlights(book.contentHash, sections.total.toLong(), saved)
            pageMessages.emit(highlightsMessage(ttuId, sections, saved))
        }
    }

    // Marked words follow lookups, "Known" and reviews while a book is open.
    LaunchedEffect(openEpub != null) {
        if (openEpub == null) return@LaunchedEffect
        combine(
            combine(container.wordKnowledge, container.pickedWords) { it, picked -> listOf(it.learning, it.learningForms, it.known, it.ignored, it.familiar, picked) },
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
        library.cancelOpening()
        activeLookup = null
        picture = null
        inBookSearchOpen = false
        placesOpen = false
        openEpub = null
    }

    /** Leaves whatever is open for the library, where a dropped file shows up. */
    fun showLibrary() {
        closeBook()
        mangaRoute = null
        reviewOpen = false; reviewWaitsSince = null
        readerSettingsOpen = false
        selectedTab = HomeTab.LIBRARY
    }

    /** Without waiting for the message to go away again. */
    fun notify(message: String) {
        scope.launch { snackbarHostState.showSnackbar(message) }
    }

    LaunchedEffect(messages) { messages.collect(::notify) }

    // The first-start screen, once: not for a library that has books or dictionaries already.
    val onboardingDone by container.onboardingSettings.done.collectAsState()
    var onboardingChecked by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!container.onboardingSettings.done.value) {
            val hasBooks = container.bookDao.observeAll().first().isNotEmpty()
            if (hasBooks || container.dictionaryRepository.dictionaries.first().isNotEmpty()) container.onboardingSettings.finish()
        }
        onboardingChecked = true
    }
    var addBookOnStart by remember { mutableStateOf<AddBookStart?>(null) }

    /** On from the first-start screen to the library, adding a book there by way of [start]. */
    fun startWith(start: AddBookStart?) {
        selectedTab = HomeTab.LIBRARY
        addBookOnStart = start
        container.onboardingSettings.finish()
    }

    // Files dropped on the window go the way of picked ones. Out of an open book: its page would cover the messages.
    LaunchedEffect(droppedFiles) {
        droppedFiles.collect { files ->
            container.onboardingSettings.finish()
            showLibrary()
            library.add(files.filter { it.isFile }.map { it.path })
        }
    }

    /** Opens the book at [characters] and keeps where the reader was, for the way back above the page. */
    suspend fun jumpTo(ttuId: Long, characters: Long, text: BookText, before: String, match: String) {
        val total = text.total.toLong()
        val from = try {
            container.ttuLibrary.bookmark(ttuId).first
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        } ?: 0L
        container.progressSync.onJump(ttuId, characters)
        container.ttuLibrary.openHit(ttuId, characters, if (total > 0) characters.toDouble() / total else 0.0, before, match)
        container.wayBack.jumped(ttuId, from, characters, total)
        pageAt = ttuId to characters
    }

    /** Asks the page where the reader is before the bookmarks hide it. */
    fun openPlaces() {
        val ttuId = openEpub?.ttuId ?: return
        activeLookup = null
        scope.launch {
            placesHere = try {
                container.ttuLibrary.bookmark(ttuId).first
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            if (openEpub?.ttuId == ttuId) placesOpen = true
        }
    }

    fun jumpBack(place: WayBack.Place) {
        scope.launch {
            val spot = container.searchableBook(place.ttuId)?.aroundPageStart(place.characters.toInt())
            runCatching {
                container.progressSync.onJump(place.ttuId, place.characters)
                container.ttuLibrary.openHit(
                    place.ttuId, place.characters, if (place.total > 0) place.characters.toDouble() / place.total else 0.0,
                    spot?.hint.orEmpty(), spot?.match.orEmpty(),
                )
                pageAt = place.ttuId to place.characters
                container.wayBack.clear()
            }
        }
    }

    val currentAwaitShown by rememberUpdatedState(awaitReaderShown)
    DisposableEffect(library) {
        library.stage = object : ReaderStage {
            override fun show(book: BookEntity) {
                openEpub = book
                pageAt = null
                activeLookup = null
                inBookSearchOpen = false
                placesOpen = false
                readerSettingsOpen = false
                reviewOpen = false; reviewWaitsSince = null
            }

            override suspend fun open(ttuId: Long) {
                val book = openEpub?.copy(ttuId = ttuId) ?: throw TtuLibraryException("The book was closed")
                openEpub = book
                val at = openAt?.takeIf { it.first == book.id }?.second
                openAt = null
                try {
                    // A question about the place hid the page: shown again, it is laid out first.
                    snapshotFlow { syncQuestion }.first { it == null }
                    currentAwaitShown?.invoke()
                    val text = at?.let { container.searchableBook(ttuId) }
                    if (at == null || text == null) {
                        val here = try {
                            container.ttuLibrary.bookmark(ttuId).first
                        } catch (_: TtuLibraryException) {
                            null
                        } ?: 0L
                        // Progress sync moved the book as it opened: "Jump back" leads to this computer's place.
                        container.progressSync.takePlaceBefore(ttuId)?.let { container.wayBack.jumped(ttuId, it.characters, here, it.total) }
                        container.ttuLibrary.open(ttuId)
                        if (pageAt == null) pageAt = ttuId to here
                    } else {
                        val spot = text.around(at.toInt().coerceIn(0, text.total))
                        jumpTo(ttuId, at.coerceIn(0, text.total.toLong()), text, spot?.hint.orEmpty(), spot?.match.orEmpty())
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: TtuLibraryException) {
                    throw e
                } catch (e: Exception) {
                    HonmaniLog.w("Honmani.library", "Opening a book failed", e)
                    throw TtuLibraryException("The reader page failed: ${e.message}")
                }
            }

            override fun failed() {
                // Back to the library: the message would be hidden behind the reader.
                openAt = null
                openEpub = null
            }
        }
        onDispose { library.stage = null }
    }

    /** [position]: a place in it, in characters, instead of where it was left. */
    fun openBookById(id: Long, position: Long? = null) {
        openAt = position?.let { id to it }
        library.open(id)
    }

    fun openMangaAt(place: MangaPlace) {
        mangaRoute = MangaRoute.Viewer(place.series, place.chapter, place.page)
    }

    fun showDictionaries() {
        selectedTab = HomeTab.SETTINGS
        dictionariesShown = true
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
                highlights.onLookup()
                val current = openEpub
                wordJob?.cancel()
                wordJob = scope.launch {
                    val tap = try {
                        withContext(Dispatchers.Default) {
                            // As on Android: the whole word under one reading, then the word around the tap.
                            message.tap.fromRubyBase()?.takeIf { it.foundWholeRubyBase(container.dictionaryLookup.lookup(it.text, it.ruby)) }
                                ?: wholeWord.of(message.tap)?.first
                        } ?: message.tap
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        HonmaniLog.w("Honmani.reader", "Finding the word's start failed", e)
                        message.tap
                    }
                    lookupTap = tap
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
                        bySelection = tap.bySelection,
                    )
                }
            }
            BridgeMessage.Dismiss -> {
                wordJob?.cancel()
                activeLookup = null
            }
            is BridgeMessage.Image -> if (openEpub != null) picture = message.bytes
            BridgeMessage.Escape -> BackHandlers.back()
            BridgeMessage.Search -> {
                if (openEpub != null) {
                    activeLookup = null
                    inBookSearchFor = ""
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
                // Also saves the characters: written here as well, the page would be measured against itself.
                container.readingTracker.onPage(message.id, message.characters, message.progress)
                container.progressSync.onPosition(message.id, message.characters)
                pageAt = message.id to message.characters
                // The last page's place, saved after the book was closed.
                if (openEpub == null) container.progressSync.flush()
                message.progress?.let { progress ->
                    scope.launch(Dispatchers.IO) { container.bookDao.setProgressByTtuId(message.id, progress) }
                }
            }
            // Like the phone's: the first click only closes an open lookup.
            is BridgeMessage.TurnPage -> if (activeLookup != null) {
                activeLookup = null
            } else {
                val key = if (message.next) "PageDown" else "PageUp"
                scope.launch { evalJs?.invoke("window.dispatchEvent(new KeyboardEvent('keydown', { code: '$key', key: '$key', bubbles: true }));") }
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

    /** Marks the word of [length] characters from [start] of the sentence looked up; it may not be the one tapped. */
    fun markWord(start: Int, length: Int) {
        val tap = lookupTap ?: return
        val earlier = tap.sentenceOffset - start
        pageMessages.tryEmit(
            // From the start of a word's furigana the page counts by itself, and only for the word tapped.
            if (tap.fromRubyBase && earlier != 0) {
                CLEAR_HIGHLIGHT_MESSAGE
            } else {
                highlightMessage(length, markColor, tap.tapNumber, tap.fromRubyBase, back = tap.back + earlier)
            },
        )
    }

    val showBookCount by container.appearanceSettings.showBookCount.collectAsState()
    val bookHash = openEpub?.contentHash
    val occurrences = remember(bookHash, showBookCount) {
        bookHash?.takeIf { showBookCount }?.let { hash ->
            BookOccurrences(
                count = { word -> container.bookWordCounts.count(hash, word.expression, word.reading, word.usuallyKana, word.wordClasses) },
                onSearch = { form ->
                    activeLookup = null
                    inBookSearchFor = form
                    inBookSearchOpen = true
                },
            )
        }
    }
    val bookPanel: @Composable (LookupRequest) -> Unit = { lookup ->
        val openDictionaries = {
            closeBook()
            showDictionaries()
        }
        CompositionLocalProvider(LocalBookOccurrences provides occurrences, LocalOpenDictionaries provides openDictionaries) {
            SharedLookupPanel(
                request = lookup,
                onClose = { activeLookup = null },
                whenAnkiReady = cardAccess::whenReady,
                resolveAiContext = { resolveEpubAiContext(lookup) },
                onWordFound = ::markWord,
                highlights = highlights,
                highlightTap = lookupTap,
            )
        }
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
                        // The page is a window above everything drawn here: a message would be behind it.
                        val message = snackbarHostState.currentSnackbarData?.visuals?.message
                        Text(
                            text = message ?: openEpub?.title.orEmpty(),
                            color = if (message == null) Color.Unspecified else MaterialTheme.colorScheme.primary,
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
                        lastJump?.let { pageAt?.let { (ttuId, here) -> container.wayBack.from(ttuId, here) } }?.let { place ->
                            TextButton(onClick = { jumpBack(place) }) { Text(stringResource(Res.string.reader_jump_back)) }
                        }
                        IconButton(
                            onClick = {
                                activeLookup = null
                                inBookSearchFor = ""
                                inBookSearchOpen = true
                            },
                        ) {
                            Icon(Icons.Default.Search, contentDescription = stringResource(Res.string.reader_menu_search))
                        }
                        IconButton(onClick = ::openPlaces) {
                            Icon(
                                painter = painterResource(Res.drawable.ic_bookmark),
                                contentDescription = stringResource(Res.string.book_places_open),
                            )
                        }
                        IconButton(
                            onClick = {
                                activeLookup = null
                                readerSettingsOpen = true
                            },
                        ) {
                            Icon(
                                painter = painterResource(Res.drawable.ic_tune),
                                contentDescription = stringResource(Res.string.reader_menu_settings),
                            )
                        }
                    },
                )
            }

            if (layoutMode == LayoutMode.Expanded) {
                Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        readerSlot(
                            readerVisible && !pageCovered,
                            Modifier.fillMaxSize(),
                            { handleBridgeMessage(it) },
                            { fn -> evalJs = fn },
                            { fn -> awaitReaderShown = fn },
                            pageMessages,
                        )
                    }
                    val lookup = activeLookup
                    if (readerVisible && lookup != null) bookPanel(lookup)
                }
            } else {
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    readerSlot(
                        readerVisible && !pageCovered,
                        Modifier.fillMaxSize(),
                        { handleBridgeMessage(it) },
                        { fn -> evalJs = fn },
                        { fn -> awaitReaderShown = fn },
                        pageMessages,
                    )
                    val lookup = activeLookup
                    if (readerVisible && lookup != null) {
                        Box(modifier = Modifier.align(Alignment.BottomCenter)) {
                            bookPanel(lookup)
                        }
                    }
                }
            }
        }

        // 2. Compose overlays and main navigation shell (only visible when readerVisible == false).
        if (!readerVisible) {
            Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                when {
                    picture != null -> PictureViewer(picture!!, onClose = { picture = null })

                    readerSettingsOpen -> {
                        ReaderSettingsScreen(onClose = { readerSettingsOpen = false })
                    }

                    placesOpen && openEpub != null -> {
                        BookPlacesScreen(
                            book = openEpub!!,
                            here = placesHere,
                            onClose = { placesOpen = false },
                            onOpen = { characters, text ->
                                val ttuId = openEpub?.ttuId
                                placesOpen = false
                                if (ttuId != null) {
                                    val spot = text.aroundPageStart(characters.toInt())
                                    scope.launch { runCatching { jumpTo(ttuId, characters, text, spot?.hint.orEmpty(), spot?.match.orEmpty()) } }
                                }
                            },
                        )
                    }

                    inBookSearchOpen && openEpub != null -> {
                        val searched = openEpub!!.ttuId
                        BookSearchScreen(
                            loadText = {
                                searched?.let { id ->
                                    try {
                                        withContext(Dispatchers.IO) { container.searchableBook(id) }
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        HonmaniLog.w("Honmani.reader", "The book's text could not be read for the search", e)
                                        null
                                    }
                                }
                            },
                            initialQuery = inBookSearchFor,
                            writtenForms = container::writtenForms,
                            onOpenHit = { hit, text ->
                                inBookSearchOpen = false
                                if (searched != null) {
                                    scope.launch { runCatching { jumpTo(searched, hit.characters.toLong(), text, hit.hint, hit.match) } }
                                }
                            },
                            onClose = { inBookSearchOpen = false },
                        )
                    }

                    reviewOpen -> {
                        ReviewScreen(
                            onClose = { reviewOpen = false },
                            onOpenDictionaries = {
                                reviewOpen = false
                                showDictionaries()
                            },
                            onOpenBook = { id, position ->
                                reviewOpen = false
                                openBookById(id, position)
                            },
                            openable = openable,
                            onOpenManga = { place ->
                                reviewOpen = false
                                openMangaAt(place)
                            },
                            onWait = { reviewWaitsSince = System.currentTimeMillis() },
                            continueBook = readNext as? ReadNext.Continue,
                        )
                    }

                    mangaRoute is MangaRoute.Viewer -> {
                        val route = mangaRoute as MangaRoute.Viewer
                        mangaViewerSlot(
                            route.seriesId,
                            route.chapterKey,
                            { mangaRoute = MangaRoute.Series(route.seriesId) },
                            { req, onDismiss ->
                                val openDictionaries = {
                                    mangaRoute = null
                                    showDictionaries()
                                }
                                CompositionLocalProvider(LocalOpenDictionaries provides openDictionaries) {
                                    SharedLookupPanelForManga(request = req, onClose = onDismiss, whenAnkiReady = cardAccess::whenReady)
                                }
                            },
                            { sid, chKey -> mangaRoute = MangaRoute.Viewer(sid, chKey) },
                            route.page,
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

                    // A moment while the app checks for books.
                    !onboardingDone && !onboardingChecked -> Surface(modifier = Modifier.fillMaxSize()) {}

                    !onboardingDone -> OnboardingScreen(
                        onTrySample = {
                            startWith(null)
                            library.addSample(it)
                        },
                        onAddBook = { startWith(AddBookStart.FILES) },
                        onFreeBooks = { startWith(AddBookStart.FREE_BOOKS) },
                        onAddServer = { startWith(AddBookStart.SERVER) },
                        onAddManga = { startWith(AddBookStart.MANGA) },
                        onSkip = container.onboardingSettings::finish,
                    )

                    else -> {
                        val counts = mapOf(HomeTab.WORDS to dueToday.size)
                        val mangaShelf by container.mangaShelfSettings.named.collectAsState()
                        fun selectTab(tab: HomeTab) {
                            // The open tab again: on to its next page, as on the phone.
                            if (tab == selectedTab && tab == HomeTab.LIBRARY) libraryTaps++
                            if (tab == selectedTab && tab == HomeTab.WORDS) wordsTaps++
                            if (tab == selectedTab && tab == HomeTab.PROGRESS) progressTaps++
                            if (tab == selectedTab && tab == HomeTab.SETTINGS) settingsTaps++
                            selectedTab = tab
                            dictionariesShown = false
                            ankiSettingsShown = false
                        }
                        val onReadNext = { next: ReadNext ->
                            when (next) {
                                is ReadNext.Continue -> library.open(next.bookId)
                                ReadNext.Library -> selectedTab = HomeTab.LIBRARY
                                ReadNext.Sample -> {
                                    selectedTab = HomeTab.LIBRARY
                                    library.addSample()
                                }
                            }
                        }
                        val tabContent: @Composable (Modifier) -> Unit = { contentModifier ->
                            Box(modifier = contentModifier) {
                                when (selectedTab) {
                                    HomeTab.LIBRARY -> LibraryScreen(
                                        bottomBar = {},
                                        viewModel = library,
                                        onShowProgress = { selectedTab = HomeTab.PROGRESS },
                                        pageCycle = libraryTaps,
                                        addBookOnStart = addBookOnStart,
                                        onAddBookStarted = { addBookOnStart = null },
                                        onOpenDictionaries = ::showDictionaries,
                                        onOpenMangaSeries = { seriesId -> mangaRoute = MangaRoute.Series(seriesId) },
                                        onOpenMangaChapter = { seriesId, chapterKey -> mangaRoute = MangaRoute.Viewer(seriesId, chapterKey) },
                                    )
                                    HomeTab.WORDS -> WordsTab(
                                        container = container,
                                        dueToday = dueToday,
                                        books = books.orEmpty(),
                                        readNext = readNext,
                                        onReadNext = onReadNext,
                                        pageCycle = wordsTaps,
                                        onOpenDictionaries = ::showDictionaries,
                                        onOpenLibrary = { selectedTab = HomeTab.LIBRARY },
                                        onStartReview = { reviewOpen = true },
                                        openable = openable,
                                        onOpenPlace = { place ->
                                            when (place) {
                                                is WordPlace.Book -> openBookById(place.bookId, place.position)
                                                is WordPlace.Manga -> openMangaAt(place.place)
                                            }
                                        },
                                    )
                                    HomeTab.PROGRESS -> ProgressTab(
                                        bottomBar = {},
                                        pageCycle = progressTaps,
                                        onOpenBook = { id -> openBookById(id) },
                                        readNext = readNext,
                                        onReadNext = onReadNext,
                                        onOpenPlace = { id, position -> openBookById(id, position) },
                                        onReview = { reviewOpen = true },
                                    )
                                    HomeTab.SETTINGS -> SettingsScreen(
                                        bottomBar = {},
                                        resetToMain = settingsTaps,
                                        showingDictionaries = dictionariesShown,
                                        onShowDictionaries = { dictionariesShown = it },
                                        showingAnkiSettings = ankiSettingsShown,
                                        onShowAnkiSettings = { ankiSettingsShown = it },
                                        onOpenReaderSettings = { readerSettingsOpen = true },
                                        onOpenProgress = { selectedTab = HomeTab.PROGRESS },
                                        onOpenSample = {
                                            selectedTab = HomeTab.LIBRARY
                                            library.addSample(it)
                                        },
                                    )
                                }
                            }
                        }

                        if (layoutMode == LayoutMode.Expanded) {
                            Row(modifier = Modifier.fillMaxSize()) {
                                HomeNavigationRail(selected = selectedTab, onSelect = ::selectTab, manga = mangaShelf, counts = counts)
                                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                    tabContent(Modifier.fillMaxSize())
                                }
                            }
                        } else {
                            Scaffold(
                                bottomBar = {
                                    HomeNavigationBar(selected = selectedTab, onSelect = ::selectTab, manga = mangaShelf, counts = counts)
                                },
                            ) { padding ->
                                tabContent(Modifier.fillMaxSize().padding(padding))
                            }
                        }
                    }
                }
            }
        }

        // A word looked up on its own, over the screen it came from.
        dictionaryRequest.value?.let { request ->
            // A new lookup for each word, with its own panel.
            key(request) {
                val owner = remember { OwnViewModels() }
                DisposableEffect(owner) { onDispose { owner.viewModelStore.clear() } }
                CompositionLocalProvider(LocalViewModelStoreOwner provides owner) {
                    LookupScreen(
                        initialText = request.text,
                        onDone = { dictionaryRequest.value = null },
                        onOpenDictionaries = {
                            dictionaryRequest.value = null
                            reviewOpen = false; reviewWaitsSince = null
                            showDictionaries()
                        },
                        preview = request.preview,
                    )
                }
            }
        }

        SyncQuestionDialog(library)

        RecordingsOffer()

        AnkiProblemDialog(onOpenCardSettings = {
            dictionaryRequest.value = null
            reviewOpen = false; reviewWaitsSince = null
            selectedTab = HomeTab.SETTINGS
            ankiSettingsShown = true
        })

        MessageHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
        )
    }
}

/** View models that live as long as one overlay, not as long as the window. */
private class OwnViewModels : ViewModelStoreOwner {
    override val viewModelStore = ViewModelStore()
}

@Composable
private fun WordsTab(
    container: HonmaniContainer,
    dueToday: List<ReviewWord>,
    books: List<BookEntity>,
    readNext: ReadNext?,
    onReadNext: (ReadNext) -> Unit,
    pageCycle: Int,
    onOpenDictionaries: () -> Unit,
    onOpenLibrary: () -> Unit,
    onStartReview: () -> Unit,
    openable: OpenablePlaces,
    onOpenPlace: (WordPlace) -> Unit,
) {
    val scope by container.reviewScope.collectAsState()
    val newWords by remember(container) { container.reviewRepository.observeNew(container.reviewSettings.newPerDay) }.collectAsState(NewWords(0, 0))
    WordsScreen(
        bottomBar = {},
        onOpenLibrary = onOpenLibrary,
        onOpenDictionaries = onOpenDictionaries,
        pageCycle = pageCycle,
        reviewDue = dueToday.size,
        reviewNew = newWords.available,
        reviewHeld = newWords.held,
        reviewAgain = newWords.again,
        reviewForgotten = remember(container) { container.reviewRepository.observeForgottenToday() }.collectAsState(0).value,
        onLearnMore = { container.learnMoreToday(onStartReview) },
        dueIds = remember(dueToday) { dueToday.mapTo(HashSet()) { it.id } },
        onStartReview = onStartReview,
        readNext = readNext,
        onReadNext = onReadNext,
        reviewChoice = ReviewScopeChoice(scope, books.filter { !it.hidden }, container::scopeCounter) { container.reviewScope.value = it },
        openable = openable,
        onOpenPlace = onOpenPlace,
    )
}
