package app.honmani.reader.ui.reader

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.honmani.reader.AppIcon
import app.honmani.reader.sharedui.ai.AiExplainState
import app.honmani.reader.sharedui.resources.highlight_removed
import app.honmani.reader.sharedui.resources.highlight_saved
import app.honmani.reader.sharedui.resources.reader_only_starred
import app.honmani.reader.sharedui.resources.review_lookups_starred
import app.honmani.reader.ui.theme.LocalEInk
import app.honmani.reader.ui.theme.PageTheme
import app.honmani.reader.HonmaniApplication
import app.honmani.reader.audio.UiSound
import app.honmani.reader.data.ai.AiSentenceContext
import app.honmani.reader.data.library.BookEntity
import app.honmani.reader.data.library.BookText
import app.honmani.reader.data.library.WayBack
import app.honmani.reader.data.review.NewWords
import app.honmani.reader.data.settings.ReaderSettings
import app.honmani.reader.data.stats.ReadingStats
import app.honmani.reader.data.words.MangaPlace
import app.honmani.reader.data.words.ReadingSession
import app.honmani.reader.diagnostics.logWarning
import app.honmani.reader.readaloud.AudiobookPhase
import app.honmani.reader.readaloud.BackgroundPlayback
import app.honmani.reader.readaloud.PronunciationRules
import app.honmani.reader.readaloud.ReadAloudPhase
import app.honmani.reader.readaloud.SpokenSentence
import app.honmani.reader.sharedui.ai.AiExplainSection
import app.honmani.reader.sharedui.manga.MangaGestureMath
import app.honmani.reader.sharedui.manga.MangaSeriesScreen
import app.honmani.reader.sharedui.manga.MangaViewerScreen
import app.honmani.reader.sharedui.platform.LayoutMode
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.LocalLayoutMode
import app.honmani.reader.sharedui.platform.LocalPlatformActions
import app.honmani.reader.sharedui.platform.pluralOf
import app.honmani.reader.sharedui.platform.rememberMessages
import app.honmani.reader.sharedui.platform.textOf
import app.honmani.reader.sharedui.reader.LocalOpenDictionaries
import app.honmani.reader.sharedui.reader.SharedLookupPanelForManga
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_undo
import app.honmani.reader.sharedui.resources.audiobook_available
import app.honmani.reader.sharedui.resources.audiobook_available_play
import app.honmani.reader.sharedui.resources.bookmark_added
import app.honmani.reader.sharedui.resources.bookmark_default_name
import app.honmani.reader.sharedui.resources.bookmark_deleted
import app.honmani.reader.sharedui.resources.bookmark_rename
import app.honmani.reader.sharedui.resources.jump_back_action
import app.honmani.reader.sharedui.resources.jump_back_message
import app.honmani.reader.sharedui.resources.reader_menu_hint
import app.honmani.reader.sharedui.resources.reader_menu_hint_open
import app.honmani.reader.sharedui.resources.reader_saved_hint
import app.honmani.reader.sharedui.resources.reader_turn_hint_horizontal
import app.honmani.reader.sharedui.resources.reader_turn_hint_scroll
import app.honmani.reader.sharedui.resources.reader_turn_hint_vertical
import app.honmani.reader.sharedui.resources.reader_webview_unsupported
import app.honmani.reader.sharedui.resources.session_left_book
import app.honmani.reader.sharedui.resources.session_left_book_action
import app.honmani.reader.sharedui.resources.session_read
import app.honmani.reader.sharedui.resources.stats_characters
import app.honmani.reader.sharedui.resources.sync_back_to
import app.honmani.reader.sharedui.resources.sync_continued
import app.honmani.reader.sharedui.resources.sync_done
import app.honmani.reader.sharedui.resources.sync_still_failed
import app.honmani.reader.ui.HomeTab
import app.honmani.reader.ui.SwipeableSnackbarHost
import app.honmani.reader.ui.anki.rememberCardAccess
import app.honmani.reader.ui.anki.rememberAnkiEnabled
import app.honmani.reader.ui.anki.showAnkiResult
import app.honmani.reader.ui.anki.showVoiceProblem
import app.honmani.reader.ui.library.ABOVE_CONTINUE
import app.honmani.reader.ui.library.ABOVE_TOOLBAR
import app.honmani.reader.ui.library.AddBookStart
import app.honmani.reader.ui.library.LibraryViewModel
import app.honmani.reader.ui.library.SyncQuestionDialog
import app.honmani.reader.ui.library.readNext
import app.honmani.reader.ui.onboarding.OnboardingScreen
import app.honmani.reader.ui.review.ReadNext
import app.honmani.reader.ui.review.ReviewScreen
import app.honmani.reader.ui.review.ReviewViewModel
import app.honmani.reader.ui.settings.AmbienceWhileReading
import app.honmani.reader.ui.settings.AutoBackupOffer
import app.honmani.reader.ui.settings.ReaderSettingsScreen
import app.honmani.reader.ui.settings.syncFailureReason
import app.honmani.reader.ui.stats.durationOf
import app.honmani.reader.ui.stats.number
import app.honmani.reader.ui.theme.CollectHaptics
import app.honmani.reader.ui.theme.CollectSounds
import app.honmani.reader.ui.theme.LocalMotionEnabled
import app.honmani.reader.ui.theme.ReadingEffect
import app.honmani.reader.ui.theme.darkBarIcons
import app.honmani.reader.ui.words.OpenablePlaces
import app.honmani.reader.widget.HonmaniWidget
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.stringResource

/**
 * The app's home: the library, words, dictionaries and settings tabs, and ッツ Ebook Reader with
 * the lookup panel once a book is open. The reader WebView stays loaded underneath the tabs (on
 * ttu's own book list, which they cover), so books open quickly and the library can hand new
 * books to ttu.
 */
@Composable
fun ReaderScreen(
    viewModel: ReaderViewModel = viewModel(factory = ReaderViewModel.factory(LocalHonmaniContainer.current)),
) {
    // Checking WebView support calls WebViewFactory.getProvider() (~25 ms on cold start), and
    // mounting the hidden WebView behind the library initializes Chromium (~135 ms). Defer both
    // until after the first frame so the library draws immediately on cold start.
    var webViewSupported by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(Unit) {
        withFrameNanos {}
        webViewSupported = isReaderWebViewSupported()
    }

    Surface(modifier = Modifier.fillMaxSize()) {
        if (webViewSupported == false) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(stringResource(Res.string.reader_webview_unsupported))
            }
        } else {
            ReaderWithTabs(viewModel, mountWebView = webViewSupported == true)
        }
    }
}

@Composable
private fun ReaderWithTabs(viewModel: ReaderViewModel, mountWebView: Boolean) {
    val panel by viewModel.panel.collectAsStateWithLifecycle()
    var atLibrary by remember { mutableStateOf(true) }
    // Keeps the tabs' saved state (Words page, scroll positions) while a book is open, so Back returns to it.
    val homeState = rememberSaveableStateHolder()
    // A picture of the book open in the zoom viewer (a tap on it).
    var picture by remember { mutableStateOf<ByteArray?>(null) }
    // Manga series/viewer overlays hosted cleanly over the EPUB WebView and tabs.
    var mangaSeriesId by rememberSaveable { mutableStateOf<String?>(null) }
    var mangaViewerSeriesId by rememberSaveable { mutableStateOf<String?>(null) }
    var mangaViewerChapterKey by rememberSaveable { mutableStateOf<String?>(null) }
    // The page the viewer opens at, for a word's "Open in manga"; null: where the reader left the chapter.
    var mangaViewerPage by rememberSaveable { mutableStateOf<Int?>(null) }
    LaunchedEffect(mangaViewerSeriesId) { if (mangaViewerSeriesId == null) mangaViewerPage = null }
    val openMangaAt = { place: MangaPlace ->
        mangaViewerPage = place.page
        mangaViewerSeriesId = place.series
        mangaViewerChapterKey = place.chapter
    }
    var aiContextProvider by remember { mutableStateOf<(suspend () -> AiSentenceContext?)?>(null) }
    val tabState = rememberSaveable { mutableStateOf(HomeTab.LIBRARY) }
    var tab by tabState
    val context = LocalContext.current
    val actions = LocalPlatformActions.current
    val messages = rememberMessages()
    val anki = rememberCardAccess()
    val ankiEnabled = rememberAnkiEnabled()
    val container = remember { (context.applicationContext as HonmaniApplication).container }
    ReadingEffect(
        container,
        manga = when {
            mangaSeriesId != null || mangaViewerSeriesId != null -> true
            atLibrary -> null
            else -> false
        },
    )
    // The manga viewer plays its own.
    AmbienceWhileReading(!atLibrary && mangaSeriesId == null && mangaViewerSeriesId == null)
    // Reading time counts while a book is on screen and the app is in front.
    val tracker = remember { container.readingTracker }
    val showPreviousSentence by container.appearanceSettings.showPreviousSentence.collectAsStateWithLifecycle()
    val showBookCount by container.appearanceSettings.showBookCount.collectAsStateWithLifecycle()
    val sentenceEnds by container.ankiSettings.sentenceEnds.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val audio = rememberReaderAudio(container, tracker, scope)
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                // With "Read aloud with the screen off" the voice goes on (PlaybackService).
                if (BackgroundPlayback.pauseWhenStopped(container.readAloudSettings.keepPlaying.value)) {
                    audio.readAloud.appStopped()
                    audio.audiobook.controller.appStopped()
                }
                // Screen-off playback is pure listening rather than reading the page, so reading
                // statistics pause here (keeping Refold "Interactive Reading w/ Audio" and speed accurate).
                tracker.setAudioPlaying(false)
                // The state collection is stopped too, so the flag is cleared here, not by the effect.
                context.findActivity()?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
            // Back with the voice still playing: the screen state did not follow it in the background.
            if (event == Lifecycle.Event.ON_START && audio.playingNow) {
                tracker.setAudioPlaying(true)
                context.findActivity()?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
            tracker.setForeground(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
            // Characters read count from ttu's positions; ask before the app may be closed.
            if (event == Lifecycle.Event.ON_STOP) {
                container.ttuLibrary.requestProgress()
                container.progressSync.flush()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            tracker.setForeground(false)
        }
    }
    // Listen or Read sentence was tapped in the open panel: the volume buttons change the volume
    // until the panel closes (they would close the panel otherwise).
    var panelSpeaking by remember { mutableStateOf(false) }
    // With "Count time while a lookup is open" off, the timer pauses while the panel is open
    // (its touches are native: the book sees no activity).
    val countDuringLookup by container.readingTimeSettings.countDuringLookup.collectAsStateWithLifecycle()
    LaunchedEffect(countDuringLookup) { tracker.setCountLookupTime(countDuringLookup) }
    LaunchedEffect(panel != null) {
        panelSpeaking = false
        tracker.setLookupOpen(panel != null)
        // The panel's word audio never talks over the reader's voice: it ends before that goes on.
        if (panel == null) container.wordAudio.stop()
        audio.readAloud.panelChanged(panel != null)
        audio.audiobook.controller.panelChanged(panel != null)
    }
    LaunchedEffect(atLibrary) {
        if (atLibrary) {
            audio.readAloud.close()
            audio.audiobook.close()
        }
        tracker.setVisible(!atLibrary)
        // Back at the library: the position reached goes to the sync server now.
        if (atLibrary) container.progressSync.flush()
    }
    // The first-start screen, once: not for a library that has books or dictionaries already.
    val onboardingDone by container.onboardingSettings.done.collectAsStateWithLifecycle()
    var onboardingChecked by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!container.onboardingSettings.done.value) {
            val books = container.bookDao.observeAll().first()
            val dictionaries = container.dictionaryRepository.dictionaries.first()
            if (books.isNotEmpty() || dictionaries.isNotEmpty()) container.onboardingSettings.finish()
        }
        onboardingChecked = true
    }
    val addBookOnStartState = remember { mutableStateOf<AddBookStart?>(null) }
    var addBookOnStart by addBookOnStartState
    val overlays = rememberReaderOverlays()
    val current = rememberCurrentBook(container)
    // ttu's last saved position (book id to characters): the menu's place follows page turns made
    // while it is open (read aloud, the audiobook), with the screen on or off.
    var savedPosition by remember { mutableStateOf<Pair<Long, Long>?>(null) }
    KeepPlayingEffect(container, audio, current.book?.title.orEmpty())
    // Bookmarks and jumps in the open book (reader menu): the list, a bookmark being named, "Back to where you were".
    val jumpSnackbar = remember { SnackbarHostState() }
    // Said about the page just left: gone once the reader turns on.
    val doneHere = listOf(Res.string.bookmark_added, Res.string.bookmark_deleted, Res.string.highlight_saved, Res.string.highlight_removed).map { stringResource(it) }
    val jumper = remember(viewModel) { PlaceJumper(viewModel.ttuLibrary, container.progressSync, scope, jumpSnackbar, container.wayBack) }
    // "Open in book" on a saved word: once its book is on screen, a jump to the lookup's place (with "Back to where you were").
    val jumpToLookup = { (bookId, position): Pair<Long, Long> ->
        val ttuId = current.ttuId
        if (ttuId != null) {
            scope.launch {
                if (container.bookDao.find(bookId)?.ttuId != ttuId) return@launch
                val text = container.searchableBook(ttuId) ?: return@launch
                val characters = position.coerceIn(0L, text.total.toLong())
                val spot = text.around(characters.toInt())
                jumper.jump(
                    ttuId, characters, text.total.toLong(), spot?.hint.orEmpty(), spot?.match.orEmpty(), text,
                    textOf(Res.string.jump_back_message, BookPlace.percent(characters, text.total.toLong())),
                    textOf(Res.string.jump_back_action),
                )
            }
        }
    }
    SideEffect { audio.pronunciationRules = PronunciationRules(current.pronunciations.map { it.text to it.reading }) }
    LaunchedEffect(atLibrary, current.ttuId) { jumpSnackbar.currentSnackbarData?.dismiss() }
    // After the effect above: the page can report the book before the reader leaves the library,
    // and leaving it would dismiss the jump's "Back to where you were".
    var bookShown by remember { mutableStateOf(false) }
    LaunchedEffect(atLibrary, current.ttuId, bookShown) {
        if (atLibrary || !bookShown) return@LaunchedEffect
        // Progress sync moved the book when it opened: said here, with the way back to this phone's place.
        current.ttuId?.let { ttuId ->
            container.progressSync.takePlaceBefore(ttuId)?.let { before ->
                val text = container.searchableBook(ttuId)
                jumper.offerBack(
                    ttuId, before.characters, before.total, text?.aroundPageStart(before.characters.toInt()),
                    textOf(Res.string.sync_continued, before.pulled.percent, before.pulled.device),
                    textOf(Res.string.sync_back_to, before.percent),
                )
            }
        }
        overlays.openAt?.let { place ->
            overlays.openAt = null
            jumpToLookup(place)
        }
    }
    val library: LibraryViewModel = viewModel(factory = LibraryViewModel.factory(container))
    // Back from a book: what the visit came to, and after a session of lookups its words, once per
    // session (ReadingSession.offersReview).
    val sessionSnackbar = remember { SnackbarHostState() }
    var bookOpenedAt by remember { mutableStateOf<Long?>(null) }
    var lastBook by remember { mutableStateOf<Long?>(null) }
    var secondsAtOpen by remember { mutableLongStateOf(0L) }
    LaunchedEffect(current.ttuId) {
        current.ttuId?.let {
            lastBook = it
            secondsAtOpen = tracker.sessionSnapshot(it).seconds
        }
    }
    var offeredSession by rememberSaveable { mutableStateOf<Long?>(null) }
    LaunchedEffect(atLibrary) {
        if (!atLibrary) {
            bookOpenedAt = System.currentTimeMillis()
            return@LaunchedEffect
        }
        val openedAt = bookOpenedAt ?: return@LaunchedEffect
        bookOpenedAt = null
        val words = container.wordRepository
        val session = words.session.first()
        val start = session.start
        val inSession = if (start == null) 0 else words.lookupCount(start).first()
        val thisVisit = words.lookupCount(openedAt).first()
        val read = lastBook?.let(tracker::sessionSnapshot)
            ?.takeIf { it.seconds - secondsAtOpen >= ReadingSession.WORTH_SAYING_SECONDS && it.characters > 0 }
            // A finished book's card says it.
            ?.takeIf { library.finishCard.value == null && !library.finishCardComing.value }
        val readText = read?.let {
            textOf(Res.string.session_read, durationOf(it.seconds), pluralOf(Res.plurals.stats_characters, it.characters.toInt(), number(it.characters)))
        }
        if (!ReadingSession.offersReview(start, inSession, thisVisit, offeredSession)) {
            if (readText != null) sessionSnackbar.showSnackbar(readText, withDismissAction = true, duration = SnackbarDuration.Short)
            return@LaunchedEffect
        }
        offeredSession = start
        val message = listOfNotNull(readText, pluralOf(Res.plurals.session_left_book, session.words.size, session.words.size)).joinToString(" · ")
        val result = sessionSnackbar.showSnackbar(
            message, textOf(Res.string.session_left_book_action), withDismissAction = true, duration = SnackbarDuration.Long,
        )
        if (result == SnackbarResult.ActionPerformed) {
            overlays.openedFromMenu = false
            overlays.sessionShown = true
        }
    }
    // It tells of the book just left: not on another tab any more.
    LaunchedEffect(atLibrary, tab) { if (!atLibrary || tab != HomeTab.LIBRARY) sessionSnackbar.currentSnackbarData?.dismiss() }
    // A passage the audiobook can't reach by turning pages: the book opens there, like a jump.
    SideEffect {
        audio.audiobook.navigate = { span ->
            val id = current.ttuId
            if (id != null) {
                scope.launch {
                    val text = container.searchableBook(id)
                    val total = text?.total ?: container.bookDao.findByTtuId(id)?.let { container.sectionStarts(it)?.total } ?: return@launch
                    // No text to look for: the page marks the passage being heard itself, and turns to it.
                    jumper.jump(
                        id, span.start.toLong(), total.toLong(), "", "", text,
                        textOf(Res.string.jump_back_message, BookPlace.percent(span.start.toLong(), total.toLong())),
                        textOf(Res.string.jump_back_action),
                    )
                }
            }
        }
    }
    val setup = rememberAudiobookSetup(container, current, audio, overlays, scope, jumpSnackbar)
    // Once per opening of a book: it counts as reading; with an audiobook the reader is told, or
    // (after "Continue listening" in the library) it plays. Never plays on its own otherwise.
    var announcedBook by rememberSaveable { mutableStateOf<String?>(null) }
    val audiobookAvailable = stringResource(Res.string.audiobook_available)
    val audiobookAvailablePlay = stringResource(Res.string.audiobook_available_play)
    // The first book ever opened: how to turn the page, until one was turned; then where the menu is.
    var turnHint by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(current.hash, atLibrary) {
        val hash = current.hash
        if (hash == null) {
            announcedBook = null
            return@LaunchedEffect
        }
        val id = current.ttuId
        if (atLibrary || announcedBook == hash || id == null) return@LaunchedEffect
        announcedBook = hash
        container.sessionModes.opened(hash)
        if (container.audiobookStore.pairing(hash) != null) {
            if (container.sessionModes.takeAutoplay(hash, SystemClock.elapsedRealtime())) {
                audio.play(id)
            } else {
                jumpSnackbar.currentSnackbarData?.dismiss()
                val result = jumpSnackbar.showSnackbar(audiobookAvailable, audiobookAvailablePlay, withDismissAction = true, duration = SnackbarDuration.Long)
                if (result == SnackbarResult.ActionPerformed) audio.play(id)
            }
        }
        // The one-time hint queues behind the audiobook snackbar (showSnackbar waits its turn).
        if (container.readerMenuHint.take()) turnHint = true
    }
    // The first playback of a session makes the book "listened to" for the library's Continue bubble.
    LaunchedEffect(audio.audiobookState.phase) {
        if (audio.audiobookState.phase == AudiobookPhase.PLAYING) audio.audiobook.hash?.let(container.sessionModes::played)
    }
    // Books opened with Honmani from other apps: added in the library, a single one opened.
    LaunchedEffect(library) {
        container.openedBooks.received.collect { uris ->
            container.onboardingSettings.finish()
            // An open book keeps its page: nothing can be added there.
            if (!atLibrary) {
                viewModel.closeBook()
                withTimeoutOrNull(5_000) { snapshotFlow { atLibrary }.first { it } }
            }
            overlays.readerSettings = false
            overlays.closeReview()
            mangaSeriesId = null
            mangaViewerSeriesId = null
            mangaViewerChapterKey = null
            tab = HomeTab.LIBRARY
            library.addOpened(uris.map { it.toString() })
        }
    }
    // Text shared from other apps becomes a book and opens.
    LaunchedEffect(library) {
        container.openedBooks.receivedText.collect { shared ->
            container.onboardingSettings.finish()
            if (!atLibrary) {
                viewModel.closeBook()
                withTimeoutOrNull(5_000) { snapshotFlow { atLibrary }.first { it } }
            }
            overlays.readerSettings = false
            overlays.closeReview()
            mangaSeriesId = null
            mangaViewerSeriesId = null
            mangaViewerChapterKey = null
            tab = HomeTab.LIBRARY
            library.addText(shared.text, shared.title)
        }
    }
    // The launcher's "Search" shortcut: Words with its search field focused, out of an open book.
    val focusSearchState = rememberSaveable { mutableStateOf(false) }
    var focusSearch by focusSearchState
    LaunchedEffect(container) {
        container.searchRequests.received.collect {
            if (!atLibrary) viewModel.closeBook()
            mangaSeriesId = null
            mangaViewerSeriesId = null
            mangaViewerChapterKey = null
            overlays.readerSettings = false
            overlays.closeReview()
            tab = HomeTab.WORDS
            focusSearch = true
        }
    }
    // The home-screen widget's "Continue reading": that book in the reader, after closing another one.
    LaunchedEffect(library) {
        container.searchRequests.bookReceived.collect { id ->
            if (!atLibrary) {
                viewModel.closeBook()
                withTimeoutOrNull(5_000) { snapshotFlow { atLibrary }.first { it } }
            }
            mangaSeriesId = null
            mangaViewerSeriesId = null
            mangaViewerChapterKey = null
            overlays.readerSettings = false
            overlays.closeReview()
            tab = HomeTab.LIBRARY
            library.open(id)
        }
    }
    // The review screen, from Words or the launcher's "Review" shortcut.
    LaunchedEffect(container) {
        container.searchRequests.reviewReceived.collect {
            if (!atLibrary) viewModel.closeBook()
            mangaSeriesId = null
            mangaViewerSeriesId = null
            mangaViewerChapterKey = null
            overlays.readerSettings = false
            tab = HomeTab.WORDS
            overlays.reviewShown = true
        }
    }
    // The widget's goal cell when no goal is set: Progress, where the goal card sets one.
    LaunchedEffect(container) {
        container.searchRequests.progressReceived.collect {
            if (!atLibrary) viewModel.closeBook()
            mangaSeriesId = null
            mangaViewerSeriesId = null
            mangaViewerChapterKey = null
            overlays.readerSettings = false
            overlays.closeReview()
            tab = HomeTab.PROGRESS
        }
    }
    // "Open card settings" from the dialog about the reader's own Anki note type.
    LaunchedEffect(container) {
        container.searchRequests.ankiSettingsReceived.collect {
            if (!atLibrary) viewModel.closeBook()
            mangaSeriesId = null
            mangaViewerSeriesId = null
            mangaViewerChapterKey = null
            overlays.readerSettings = false
            overlays.closeReview()
            overlays.dictionariesShown = false
            tab = HomeTab.SETTINGS
            overlays.ankiSettingsShown = true
        }
    }
    // "Open dictionaries" from the lookup window when no dictionaries are installed.
    LaunchedEffect(container) {
        container.searchRequests.dictionariesReceived.collect {
            if (!atLibrary) viewModel.closeBook()
            mangaSeriesId = null
            mangaViewerSeriesId = null
            mangaViewerChapterKey = null
            overlays.readerSettings = false
            overlays.closeReview()
            overlays.ankiSettingsShown = false
            tab = HomeTab.SETTINGS
            overlays.dictionariesShown = true
        }
    }
    // Words due, for the badge on the Words tab, and the new words a session would start.
    // Books are only needed by the library tabs and ReviewScreen, not while reading in the WebView
    // (collecting them while reading recomposed ReaderWithTabs on every page-turn progress write).
    val reviewScope by container.reviewScope.collectAsStateWithLifecycle()
    val observeLibraryLists = atLibrary || overlays.reviewShown
    val reviewBooks by produceState(emptyList<BookEntity>(), container, observeLibraryLists) {
        if (observeLibraryLists) container.bookDao.observeAll().collect { value = it }
    }
    // Pre-prepare the most recently opened ("Continue reading") book in ttu while idle at the library.
    val prewarmTtuId = remember(reviewBooks) {
        reviewBooks.filter { !it.hidden && it.lastOpenedAt != null && it.ttuId != null }
            .maxByOrNull { it.lastOpenedAt!! }?.ttuId
    }
    LaunchedEffect(atLibrary, mountWebView, prewarmTtuId) {
        if (atLibrary && mountWebView && prewarmTtuId != null) {
            viewModel.ttuLibrary.prewarm(prewarmTtuId)
        }
    }
    // Preload dictionary presets, word-class flags, and SQLite index pages off the main thread
    // once the first frame has drawn so the first word lookup avoids cold DB setup.
    LaunchedEffect(mountWebView) {
        if (!mountWebView) return@LaunchedEffect
        delay(200)
        withContext(Dispatchers.IO) {
            runCatching { container.dictionaryLookup.warmUp() }
        }
    }
    val mangaLibrary by container.mangaLibraryStore.state.collectAsStateWithLifecycle()
    val openable = remember(reviewBooks, mangaLibrary) {
        OpenablePlaces(reviewBooks.mapTo(HashSet()) { it.id }, OpenablePlaces.mangaChapters(mangaLibrary))
    }
    val dueToday by remember(container) {
        flow { emitAll(container.reviewRepository.observeDueToday(container.reviewSettings.reviewsPerDay)) }
    }.collectAsStateWithLifecycle(emptyList())
    val reviewNew by remember(container) {
        flow { emitAll(container.reviewRepository.observeNew(container.reviewSettings.newPerDay)) }
    }.collectAsStateWithLifecycle(NewWords(0, 0))
    LaunchedEffect(viewModel) {
        viewModel.ankiResults.collect { (expression, result) -> showAnkiResult(messages, expression, result) }
    }
    CollectHaptics(viewModel.haptics)
    CollectSounds(viewModel.sounds)
    LaunchedEffect(viewModel) {
        viewModel.voiceProblems.collect { showVoiceProblem(messages, it) }
    }
    PanelUndo(viewModel, jumpSnackbar)

    // The words with a review card due today, for their tint in the book (word-marks.js).
    val dueWords = remember(dueToday) { dueToday.mapTo(HashSet()) { it.expression } as Set<String> }

    // While a book is open: the words being learned, how they were written, and the known and
    // ignored words, so marks follow lookups and "Mark as learned" (word-marks.js).
    val learning by produceState<List<Set<String>?>?>(null, atLibrary) {
        value = null
        if (!atLibrary) {
            combine(container.wordKnowledge, container.pickedWords) { it, picked -> listOf(it.learning, it.learningForms, it.known, it.ignored, it.familiar, picked) }
                .distinctUntilChanged()
                .collect { value = it }
        }
    }

    // Reader settings the app itself acts on (volume buttons, long-press lookup), kept in ttu's
    // storage: read when the page is there, again when a book opens (the first time may have
    // failed) and after the reader settings close.
    var settingsVersion by remember { mutableStateOf(0) }
    val appSettings by produceState(ReaderSettings(), mountWebView, atLibrary, overlays.readerSettings, settingsVersion) {
        if (!mountWebView || overlays.readerSettings) return@produceState
        value = try {
            ReaderSettings.fromStorage(viewModel.ttuLibrary.readSettings()).also {
                // The rest of the app drops its animations in E-ink mode too.
                container.appearanceSettings.setEInk(it.eInk)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logWarning("Honmani.reader", "Reading the reader settings failed", e)
            value
        }
    }

    // The book's background, also behind the status and navigation bars while a book is shown.
    var bookBackground by remember { mutableStateOf<Color?>(null) }
    val mangaOpen = mangaSeriesId != null || (mangaViewerSeriesId != null && mangaViewerChapterKey != null)
    // Back from the book or manga of a card: the review goes on where it was, unless the look became reading.
    val atHome = atLibrary && !mangaOpen
    LaunchedEffect(atHome) {
        val since = overlays.reviewWaitsSince
        if (atHome && since != null) {
            overlays.reviewWaitsSince = null
            if (System.currentTimeMillis() - since < ReviewViewModel.WAIT_FOR_BOOK_MS) overlays.reviewShown = true
        }
    }
    val pageLook = overlays.readerSettings && !atLibrary && !overlays.allReaderSettings
    LaunchedEffect(overlays.readerSettings) { if (!overlays.readerSettings) overlays.allReaderSettings = false }
    SideEffect { AppIcon.somethingOpen = !atLibrary || mangaOpen || overlays.reviewShown }
    val appOverlay = overlays.readerSettings || overlays.searchShown || overlays.reviewShown || mangaOpen
    val frame = when {
        atLibrary || (appOverlay && !pageLook) -> null
        picture != null -> Color.Black
        else -> bookBackground
    }
    // The search fills the screen in the page's light or dark, except on e-ink (PageTheme).
    val pageSearch = overlays.searchShown && !atLibrary && !LocalEInk.current
    BarIcons(background = if (pageSearch) bookBackground else frame)
    ImmersiveBars(hidden = appSettings.hidesBars(atLibrary, appOverlay))
    val looksUp by viewModel.countedTap.collectAsStateWithLifecycle()
    FirstBookHints(
        inBook = !atLibrary && panel == null,
        wordSaved = looksUp != null,
        turnHint = turnHint,
        onTurnHintDone = { turnHint = false },
        position = savedPosition?.takeIf { it.first == current.ttuId }?.second ?: 0,
        settings = appSettings,
        snackbar = jumpSnackbar,
        onOpenMenu = viewModel::openMenu,
    )

    // The room the read-aloud bar takes: the book lays itself out above it, since a bar over the
    // page would cut the end off every column of vertical text.
    val readAloudBarShown = audio.readAloudState.phase != ReadAloudPhase.OFF && !atLibrary
    val audiobookBarShown = audio.audiobookState.phase != AudiobookPhase.OFF && !atLibrary
    var readAloudBarHeight by remember { mutableStateOf(0.dp) }
    val bookBottom = if (readAloudBarShown || audiobookBarShown) readAloudBarHeight else 0.dp

    val density = LocalDensity.current
    val windowSize = LocalWindowInfo.current.containerSize
    val layoutMode = if (with(density) { windowSize.width.toDp() } >= 840.dp) LayoutMode.Expanded else LayoutMode.Compact
    var readerHeightPx by remember { mutableIntStateOf(0) }
    val readerAvailableHeight = with(density) { (if (readerHeightPx > 0) readerHeightPx else windowSize.height).toDp() }
    // The page slides up while the lookup panel would cover the word it explains.
    var marked by remember { mutableStateOf<BridgeMessage.Marked?>(null) }
    var pageTop by remember { mutableFloatStateOf(0f) }
    var pageHeight by remember { mutableIntStateOf(0) }
    var panelOpensAt by remember { mutableIntStateOf(0) }
    val panelShown = panel != null
    LaunchedEffect(panelShown) { if (!panelShown) marked = null }
    val wantedShift = marked?.takeIf { panelShown && !atLibrary }?.let { word ->
        MangaGestureMath.shiftAbovePanel(
            top = word.top * pageHeight,
            bottom = word.bottom * pageHeight,
            containerHeight = readerHeightPx - pageTop,
            panelHeight = panelOpensAt.toFloat(),
            topSpace = 0f,
            gap = with(density) { ABOVE_PANEL.toPx() },
        )
    } ?: 0f
    val pageShift = animateFloatAsState(wantedShift, if (LocalMotionEnabled.current) tween(PAGE_SHIFT_MS) else snap(), label = "pageShift")
    CompositionLocalProvider(LocalLayoutMode provides layoutMode) {
        Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { readerHeightPx = it.height }
                .then(frame?.let { Modifier.background(it) } ?: Modifier),
        ) {
            if (mountWebView) ReaderWebView(
                onLookup = viewModel::onTap,
                onDismiss = viewModel::dismiss,
                highlight = viewModel.highlight,
                diagnostics = container.readerDiagnostics,
                ttuLibrary = viewModel.ttuLibrary,
                booksDir = viewModel.booksDir,
                onBookChanged = {
                    current.ttuId = it
                    viewModel.onBookChanged(it)
                    tracker.setBook(it)
                },
                onActivity = tracker::onActivity,
                onPage = { ttuId, characters, progress ->
                    if (savedPosition?.let { it.first == ttuId && it.second != characters } == true) {
                        jumpSnackbar.currentSnackbarData?.takeIf { it.visuals.message in doneHere }?.dismiss()
                    }
                    savedPosition = ttuId to characters
                    overlays.contentsFrom?.let { (from, total) ->
                        overlays.contentsFrom = null
                        if (ttuId == current.ttuId && !atLibrary && abs(characters - from) >= WayBack.near(total)) container.wayBack.jumped(ttuId, from, characters, total)
                    }
                    tracker.onPage(ttuId, characters, progress)
                    container.progressSync.onPosition(ttuId, characters)
                    // A late bookmark save from a page turned right before pressing Back arrives
                    // after LaunchedEffect(atLibrary) already flushed: flush it immediately.
                    if (atLibrary) container.progressSync.flush()
                },
                onOpenSettings = {
                    viewModel.dismiss()
                    overlays.openedFromMenu = false
                    overlays.readerSettings = true
                },
                onOpenMenu = viewModel::openMenu,
                onContentsClosedByBack = {
                    if (overlays.contentsFromMenu) viewModel.openMenu()
                    overlays.contentsFromMenu = false
                    overlays.contentsFrom = null
                },
                onImage = {
                    viewModel.dismiss()
                    picture = it
                },
                closeRequests = viewModel.closeRequests,
                onAtLibraryChanged = {
                    // Back from a book (or ttu's settings): what was read goes into the backup.
                    if (it && !atLibrary) {
                        // The book's time is counted first (the effect below repeats it harmlessly).
                        tracker.setVisible(false)
                        container.saveAutoBackup()
                        HonmaniWidget.refresh(context)
                        if (current.ttuId == null) settingsVersion++
                    }
                    atLibrary = it
                    if (it) {
                        bookShown = false
                        picture = null
                        setup.discardPickedAudio()
                        overlays.closeBookOverlays()
                        viewModel.dismiss()
                        library.bookClosed()
                    }
                },
                onBackground = { bookBackground = Color(it) },
                marks = { texts, mode, knownWords, sentences, dueMarks, isStale ->
                    container.wordMarker.mark(texts, mode, knownWords, sentences, dueMarks, isStale)
                },
                marksKey = learning?.let { Triple(it, dueWords, sentenceEnds) },
                sentenceEnds = sentenceEnds,
                highlightsMessage = { bookId ->
                    container.bookDao.findByTtuId(bookId)?.let { book ->
                        container.sectionStarts(book)?.let { sections ->
                            highlightsMessage(bookId, sections, container.highlightDao.observe(book.contentHash).first())
                        }
                    }
                },
                highlightsKey = current.highlights,
                readAloudMessages = audio.pageMessages,
                onReadAloud = { message ->
                    when (message) {
                        is BridgeMessage.ReadAloudSentences ->
                            audio.readAloud.onSentences(message.gen, message.items.map { SpokenSentence(it.i, it.text) }, message.end)
                        is BridgeMessage.ReadAloudLost -> audio.readAloud.onLost(message.gen)
                        is BridgeMessage.AudiobookLost -> audio.audiobook.controller.onLost(message.gen)
                        is BridgeMessage.FollowState -> {
                            audio.readAloud.viewDetached(message.detached)
                            audio.audiobook.controller.viewDetached(message.detached)
                        }
                        else -> Unit
                    }
                },
                // With the screen off the new WebView has no size until the app is back: read aloud, which
                // asks the page for its sentences, pauses until then. The audiobook plays from its own
                // file and goes on.
                onRendererGone = { audio.readAloud.pageGone() },
                onBookShown = {
                    audio.readAloud.pageReloaded()
                    audio.audiobook.controller.pageReloaded()
                    bookShown = true
                },
                onRegisterContextProvider = { aiContextProvider = it },
                prewarmTtuId = prewarmTtuId,
                volumeKeysTurnPages = VolumeKeys.turnPages(appSettings.volumeKeys, readAloudBarShown || audiobookBarShown, panelSpeaking),
                hideSelectionToolbar = appSettings.selectionLookup,
                panelOpen = panel != null,
                onMarked = { marked = it },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = bookBottom)
                    .consumeWindowInsets(PaddingValues(bottom = bookBottom))
                    // In immersive mode a book fills the screen, also under bars a swipe shows for
                    // a moment: keep the same insets while covered at the library so uncovering a
                    // parked book never resizes the WebView or reflows the page.
                    .windowInsetsPadding(if (appSettings.immersive) bookInsets else WindowInsets.safeDrawing)
                    .onGloballyPositioned { page ->
                        pageTop = page.positionInParent().y
                        pageHeight = page.size.height
                    }
                    .clipToBounds()
                    // Moved, not laid out again: the page itself never notices.
                    .offset { IntOffset(0, pageShift.value.roundToInt()) },
            )
            ReaderAudioBars(audio, overlays, readAloudBarShown, audiobookBarShown, readAloudBarHeight) { readAloudBarHeight = it }
            val state = panel
            val highlightControls = rememberHighlightControls(current, container, scope, jumpSnackbar, appSettings.selectionLookup, viewModel::dismiss)
            val countedTap by viewModel.countedTap.collectAsStateWithLifecycle()
            // Keep LookupPanel's Surface, header, and LazyColumn item slots warm while reading
            // (starting shortly after the book is shown so it never competes with book opening).
            // Hidden it holds no word, so the same word tapped again starts folded and at the top.
            var panelWarmed by remember { mutableStateOf(false) }
            LaunchedEffect(atLibrary, bookShown) {
                if (atLibrary) {
                    panelWarmed = false
                } else if (bookShown && !panelWarmed) {
                    delay(150)
                    panelWarmed = true
                }
            }
            if (!atLibrary && (state != null || panelWarmed)) {
                val panelState = state ?: WARM_PANEL_STATE
                // The frame after this state was first composed: it has been drawn (for the log).
                LaunchedEffect(state) {
                    if (state != null) {
                        withFrameNanos {}
                        viewModel.onPanelDrawn(state)
                    }
                }
                // Composed after the WebView, so back closes the panel first.
                BackHandler(enabled = state != null) { if (!viewModel.back()) viewModel.dismiss() }
                val bookHash = current.hash
                val occurrences = remember(bookHash, showBookCount) {
                    bookHash?.takeIf { showBookCount }?.let { hash ->
                        BookOccurrences(
                            count = { word -> container.bookWordCounts.count(hash, word.expression, word.reading, word.usuallyKana, word.wordClasses) },
                            onSearch = { form ->
                                viewModel.dismiss()
                                overlays.openedFromMenu = false
                                overlays.searchQuery = form
                                overlays.searchShown = true
                            },
                        )
                    }
                }
                // Kept here, not in the panel's list: scrolled away there, a conversation would be gone and its question cancelled.
                val aiState = remember(state?.firstTap) {
                    AiExplainState(AiSentenceContext(selectedSentence = state?.firstTap?.sentence.orEmpty()))
                }
                val aiEnabled by container.aiSettings.enabled.collectAsStateWithLifecycle()
                val aiHasKey by container.aiSettings.hasDedicatedKey.collectAsStateWithLifecycle()
                val aiReusesKey by container.aiSettings.reuseGoogleCloudKey.collectAsStateWithLifecycle()
                // Decrypts the key: not at every recomposition.
                val aiConfigured = remember(aiEnabled, aiHasKey, aiReusesKey) { container.aiSettings.isConfigured }
                CompositionLocalProvider(LocalBookOccurrences provides occurrences) {
                    PageTheme(container, bookBackground) {
                    LookupPanel(
                        state = panelState,
                        onClose = { viewModel.dismiss(panelState.tap) },
                        onAddToAnki = { group -> anki.whenReady { viewModel.addToAnki(group) } },
                        showAnki = ankiEnabled,
                        onSetStarred = viewModel::setStarred,
                        onSaveInstead = viewModel::saveInstead,
                        onSetIgnored = viewModel::setIgnored,
                        onMarkLearned = viewModel::markLearned,
                        onReview = viewModel::reviewWord,
                        onSetFurigana = viewModel::setFurigana,
                        onSetMeaning = viewModel::setMeaning,
                        onEditLookup = { actions.openInDictionary(it) },
                        onListen = { group ->
                            panelSpeaking = true
                            viewModel.listen(group)
                        },
                        onLookupWord = viewModel::lookupWord,
                        onShowKanji = viewModel::showKanji,
                        onBack = { viewModel.back() },
                        previousSentence = if (showPreviousSentence) panelState.tap.previousSentence else "",
                        onReadSentence = {
                            panelSpeaking = true
                            viewModel.readSentence()
                        },
                        onReadAloudHere = panelState.tap.tapNumber.takeIf { it > 0 }?.let { tap ->
                            {
                                viewModel.dismiss()
                                // One voice at a time, as the menu's Read aloud.
                                audio.audiobook.close()
                                audio.readAloud.startAt(tap)
                            }
                        },
                        onDontCount = if (state != null && countedTap == state.tap) viewModel::dontCount else null,
                        onShorterMatch = { viewModel.changeMatch(longer = false) },
                        onLongerMatch = { viewModel.changeMatch(longer = true) },
                        onOpenDictionaries = {
                            // Leave the book for the Dictionaries screen, until Back.
                            overlays.dictionariesFromBook = current.ttuId
                            tab = HomeTab.SETTINGS
                            overlays.dictionariesShown = true
                            viewModel.ttuLibrary.show(LIBRARY_PATH)
                        },
                        highlight = state?.let { highlightControls(it.tap) },
                        aiExplain = if (state is LookupPanelState.Results && state.tap.sentence.isNotBlank() && aiConfigured) {
                            {
                                val baseContext = remember(state.tap, state.groups) {
                                    AiSentenceContext(
                                        selectedSentence = state.tap.sentence,
                                        beforeSentences = listOfNotNull(state.tap.previousSentence.takeIf { it.isNotBlank() }),
                                        afterSentences = emptyList(),
                                        targetWord = state.groups.firstOrNull()?.expression ?: state.tap.text,
                                    )
                                }
                                AiExplainSection(
                                    context = baseContext,
                                    state = aiState,
                                    scope = scope,
                                    aiSettings = container.aiSettings,
                                    geminiClient = container.geminiClient,
                                    onLookupJapanese = viewModel::lookupWord,
                                    resolveContext = {
                                        val live = aiContextProvider?.invoke()
                                        if (live != null && live.selectedSentence.isNotBlank()) {
                                            live.copy(targetWord = baseContext.targetWord)
                                        } else {
                                            baseContext
                                        }
                                    },
                                )
                            }
                        } else {
                            null
                        },
                        availableHeight = readerAvailableHeight,
                        onOpensAt = { panelOpensAt = it },
                        visible = state != null,
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                    }
                }
            }
            WelcomeBackCard(
                bookId = current.book?.id,
                shown = !atLibrary && bookShown,
                position = savedPosition?.takeIf { it.first == current.ttuId }?.second,
                stored = current.book?.characters,
                hidden = panel != null || appOverlay,
                modifier = Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(bottom = bookBottom),
            )
            val viewing = picture
            if (viewing != null && !atLibrary) {
                PictureViewer(viewing, onClose = { picture = null })
            }
        }
        // A picture belongs to the book it was in.
        LaunchedEffect(atLibrary) { if (atLibrary) picture = null }
        if (atLibrary && !onboardingDone) {
            if (onboardingChecked) {
                OnboardingScreen(
                    onTrySample = {
                        tab = HomeTab.LIBRARY
                        container.onboardingSettings.finish()
                        library.addSample(it)
                    },
                    onAddBook = {
                        tab = HomeTab.LIBRARY
                        addBookOnStart = AddBookStart.FILES
                        container.onboardingSettings.finish()
                    },
                    onFreeBooks = {
                        tab = HomeTab.LIBRARY
                        addBookOnStart = AddBookStart.FREE_BOOKS
                        container.onboardingSettings.finish()
                    },
                    onAddServer = {
                        tab = HomeTab.LIBRARY
                        addBookOnStart = AddBookStart.SERVER
                        container.onboardingSettings.finish()
                    },
                    onAddManga = {
                        tab = HomeTab.LIBRARY
                        addBookOnStart = AddBookStart.MANGA
                        container.onboardingSettings.finish()
                    },
                    onSkip = container.onboardingSettings::finish,
                )
            } else {
                // A moment while the app checks for books; covers ttu's list like the tabs.
                Surface(modifier = Modifier.fillMaxSize()) {}
            }
        } else if (atLibrary) {
            homeState.SaveableStateProvider("home") {
                HomeTabs(
                    tabState, focusSearchState, addBookOnStartState, overlays, library, container, container.readerDiagnostics,
                    dueToday, reviewNew, reviewScope, reviewBooks,
                    onOpenMangaSeries = { mangaSeriesId = it },
                    onOpenMangaChapter = { s, c ->
                        mangaViewerSeriesId = s
                        mangaViewerChapterKey = c
                    },
                    openable = openable,
                    onOpenManga = openMangaAt,
                    covered = mangaSeriesId != null || mangaViewerSeriesId != null,
                )
            }
        }
        val openMangaSeries = mangaSeriesId
        val viewerSeries = mangaViewerSeriesId
        val viewerChapter = mangaViewerChapterKey
        if (openMangaSeries != null && viewerSeries == null) {
            Surface(modifier = Modifier.fillMaxSize()) {
                MangaSeriesScreen(
                    seriesId = openMangaSeries,
                    onBack = { mangaSeriesId = null },
                    onOpenChapter = { s, c ->
                        mangaViewerSeriesId = s
                        mangaViewerChapterKey = c
                    },
                )
            }
        }
        if (viewerSeries != null && viewerChapter != null) {
            Surface(modifier = Modifier.fillMaxSize()) {
                MangaViewerScreen(
                    seriesId = viewerSeries,
                    chapterKey = viewerChapter,
                    atPage = mangaViewerPage,
                    volumeKeys = appSettings.volumeKeys,
                    onBack = {
                        mangaViewerSeriesId = null
                        mangaViewerChapterKey = null
                        mangaViewerPage = null
                    },
                    onOpenSeries = {
                        mangaSeriesId = viewerSeries
                        mangaViewerSeriesId = null
                        mangaViewerChapterKey = null
                        mangaViewerPage = null
                    },
                    lookupSlot = { request, onClose ->
                        CompositionLocalProvider(LocalOpenDictionaries provides container.searchRequests::openDictionaries) {
                            SharedLookupPanelForManga(request = request, onClose = onClose, whenAnkiReady = anki::whenReady)
                        }
                    },
                    onOpenChapter = { s, c ->
                        mangaViewerPage = null
                        mangaViewerSeriesId = s
                        mangaViewerChapterKey = c
                    },
                )
            }
        }
        // A backup Android brought back from the previous phone, offered once on a new install.
        AutoBackupOffer()
        // Progress sync asks before going back to another device's earlier place in a book.
        SyncQuestionDialog(library)
        val menuOpen by viewModel.menuOpen.collectAsStateWithLifecycle()
        // The book's text, read once the menu, the bookmark list or a new bookmark needs it (the slider, names, the page's
        // spot) and kept while the book stays open, so the menu's slider is ready at once the next time.
        val textWanted by rememberUpdatedState(menuOpen || overlays.bookmarksShown || overlays.bookmarkDraft != null || overlays.highlightsShown)
        val bookText by produceState<BookText?>(null, current.ttuId, atLibrary) {
            value = null
            val id = current.ttuId
            if (atLibrary || id == null) return@produceState
            snapshotFlow { textWanted }.first { it }
            value = container.searchableBook(id)
        }
        val textAt = remember(bookText) { bookText?.let { text -> { characters: Long -> BookPlace.preview(text.around(characters.toInt())) } } }
        // Back from a sub-screen that came from the menu: close it and show the menu again; null otherwise.
        val backToMenu = { close: () -> Unit -> if (overlays.openedFromMenu) ({ close(); viewModel.openMenu() }) else null }
        val jumpMessage = { percent: Int -> textOf(Res.string.jump_back_message, percent) }
        val backLabel = stringResource(Res.string.jump_back_action)
        val defaultName = { percent: Int -> textOf(Res.string.bookmark_default_name, percent) }
        val bookmarkDeleted = stringResource(Res.string.bookmark_deleted)
        val bookmarkAdded = stringResource(Res.string.bookmark_added)
        val renameLabel = stringResource(Res.string.bookmark_rename)
        val undoLabel = stringResource(Res.string.action_undo)
        if (menuOpen && !atLibrary) {
            val syncState by container.koSyncStatus.state.collectAsStateWithLifecycle()
            val syncFailure = syncState.failureFor(current.ttuId)
            val opened by produceState<MenuPlace?>(null, bookText) {
                val id = current.ttuId
                val text = bookText
                value = if (id == null || text == null) null else {
                    val characters = try {
                        viewModel.ttuLibrary.bookmark(id).first
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        null
                    }
                    // The speed the book's sheet uses for its time left.
                    val speed = try {
                        val days = container.readingDao.observeAll().first()
                        ReadingStats.speedIn(days.filter { it.bookId == current.book?.id }, days, container.dayClock.today())
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        null
                    }
                    MenuPlace(characters ?: 0L, text.total, speed, text.chapters)
                }
            }
            // Only saves made while the menu is open: an older one may predate a position set otherwise (sync).
            val savedAtOpen = remember { savedPosition }
            val place = opened?.let { base ->
                savedPosition?.takeIf { it !== savedAtOpen && it.first == current.ttuId }
                    ?.let { base.copy(characters = it.second) } ?: base
            }
            val sessionSnapshot = remember(current.ttuId) { current.ttuId?.let(container.readingTracker::sessionSnapshot) }
            val sessionSince = sessionSnapshot?.startedAt ?: bookOpenedAt
            val sessionLookups by produceState(0, current.ttuId, sessionSince) {
                value = if (sessionSince != null) container.wordRepository.lookupCount(sessionSince).first() else 0
            }
            // Nothing to tell in the first minute.
            val session = sessionSnapshot?.takeIf { it.seconds >= 60 }?.let {
                MenuSessionStats(it.seconds, it.characters, it.charactersPerHour, sessionLookups)
            }
            val lastJump by container.wayBack.place.collectAsStateWithLifecycle()
            val wayBack = place?.let { here -> lastJump?.let { current.ttuId?.let { id -> container.wayBack.from(id, here.characters) } } }
            PageTheme(container, bookBackground) {
            ReaderMenuSheet(
                showProgress = appSettings.showProgress,
                syncFailure = syncFailure?.let { syncFailureReason(it) },
                onSyncNow = {
                    viewModel.closeMenu()
                    val ttuId = current.ttuId
                    scope.launch {
                        val sync = container.progressSync
                        if (sync.syncNow()) {
                            val failed = container.koSyncStatus.state.value.failure != null
                            jumpSnackbar.showSnackbar(textOf(if (failed) Res.string.sync_still_failed else Res.string.sync_done))
                            return@launch
                        }
                        if (ttuId == null) return@launch
                        // Nothing waited to be sent: the failure came from opening the book, so that pull runs again.
                        val book = container.bookDao.findByTtuId(ttuId) ?: return@launch
                        val ttu = viewModel.ttuLibrary
                        var moved: Pair<Long, Double>? = null
                        sync.takePlaceBefore(ttuId)
                        var ttuFailed = false
                        val pulled = try {
                            sync.pull(book, ttuId, bookmark = { ttu.bookmark(ttuId) }, setBookmark = { c, p -> moved = c to p }, ask = library::askSync)
                        } catch (_: TtuLibraryException) {
                            ttuFailed = true
                            null
                        }
                        val destination = moved
                        if (destination == null || pulled == null) {
                            val failed = ttuFailed || container.koSyncStatus.state.value.failure != null
                            jumpSnackbar.showSnackbar(textOf(if (failed) Res.string.sync_still_failed else Res.string.sync_done))
                            return@launch
                        }
                        val (characters, progress) = destination
                        val text = container.searchableBook(ttuId)
                        val spot = text?.around(characters.toInt())
                        try {
                            ttu.openHit(ttuId, characters, progress, spot?.hint.orEmpty(), spot?.match.orEmpty())
                        } catch (_: TtuLibraryException) {
                            jumpSnackbar.showSnackbar(textOf(Res.string.sync_still_failed))
                            return@launch
                        }
                        val message = textOf(Res.string.sync_continued, pulled.percent, pulled.device)
                        sync.takePlaceBefore(ttuId)?.let { before ->
                            jumper.offerBack(
                                ttuId, before.characters, before.total, text?.aroundPageStart(before.characters.toInt()),
                                message, textOf(Res.string.sync_back_to, before.percent),
                            )
                        } ?: jumpSnackbar.showSnackbar(message)
                    }
                },
                place = place,
                wayBackPercent = wayBack?.let { BookPlace.percent(it.characters, it.total) },
                onWayBack = {
                    val text = bookText
                    if (wayBack != null) {
                        viewModel.closeMenu()
                        jumper.back(wayBack, text)
                    }
                },
                textAt = textAt,
                session = session,
                onJump = { characters ->
                    val id = current.ttuId
                    val text = bookText
                    if (id != null && text != null) {
                        viewModel.closeMenu()
                        val spot = text.around(characters.toInt())
                        jumper.jump(
                            id, characters, text.total.toLong(), spot?.hint.orEmpty(), spot?.match.orEmpty(), text,
                            jumpMessage(BookPlace.percent(characters, text.total.toLong())), backLabel,
                        )
                    }
                },
                bookmarkHere = place?.let { BookPlace.bookmarkAt(current.bookmarks, it.characters) }?.name,
                onRemoveBookmark = {
                    val here = place?.let { BookPlace.bookmarkAt(current.bookmarks, it.characters) }
                    if (here != null) {
                        viewModel.closeMenu()
                        scope.launch {
                            container.bookmarkDao.delete(here.id)
                            jumpSnackbar.currentSnackbarData?.dismiss()
                            val result = jumpSnackbar.showSnackbar(bookmarkDeleted, undoLabel, duration = SnackbarDuration.Long)
                            if (result == SnackbarResult.ActionPerformed) container.bookmarkDao.put(here)
                        }
                    }
                },
                onAddBookmark = {
                    val text = bookText
                    val here = place
                    val hash = current.hash
                    if (text != null && here != null && hash != null) {
                        viewModel.closeMenu()
                        val added = BookPlace.newBookmark(
                            hash, text, here.characters, defaultName(BookPlace.percent(here.characters, here.total.toLong())), System.currentTimeMillis(),
                        )
                        // Saved at once under the text found there; the snackbar offers to name it.
                        scope.launch {
                            val id = container.bookmarkDao.put(added)
                            container.uiSounds.play(UiSound.MARK)
                            jumpSnackbar.currentSnackbarData?.dismiss()
                            val result = jumpSnackbar.showSnackbar(bookmarkAdded, renameLabel, duration = SnackbarDuration.Short)
                            if (result == SnackbarResult.ActionPerformed) {
                                overlays.bookmarkDraft = BookmarkDraft(added.characters, added.total, added.name, id)
                            }
                        }
                    }
                },
                onBookmarks = {
                    viewModel.closeMenu()
                    overlays.openedFromMenu = true
                    overlays.listPlace = place?.characters
                    overlays.bookmarksShown = true
                },
                onHighlights = {
                    viewModel.closeMenu()
                    overlays.openedFromMenu = true
                    overlays.listPlace = place?.characters
                    overlays.highlightsShown = true
                },
                onContents = {
                    viewModel.closeMenu()
                    overlays.contentsFromMenu = true
                    overlays.contentsFrom = place?.let { it.characters to it.total.toLong() }
                    // Tapped before the menu had read the place: asked for while the contents are open.
                    val book = current.book
                    if (place == null && book?.ttuId != null) scope.launch {
                        val from = try {
                            viewModel.ttuLibrary.bookmark(book.ttuId!!).first
                        } catch (_: TtuLibraryException) {
                            null
                        }
                        val total = container.sectionStarts(book)?.total
                        if (from != null && total != null && overlays.contentsFromMenu && current.ttuId == book.ttuId) overlays.contentsFrom = from to total.toLong()
                    }
                    viewModel.ttuLibrary.openContents()
                },
                onSearch = {
                    viewModel.closeMenu()
                    overlays.openedFromMenu = true
                    overlays.searchQuery = ""
                    overlays.searchShown = true
                },
                onReadAloud = {
                    viewModel.closeMenu()
                    // One voice at a time: the recording stops when the phone starts reading.
                    audio.audiobook.close()
                    audio.readAloud.start()
                },
                pronunciationCount = current.pronunciations.size,
                onPronunciations = {
                    viewModel.closeMenu()
                    overlays.openedFromMenu = true
                    overlays.pronunciationsShown = true
                },
                audiobookPaired = setup.paired || setup.generated != null,
                onAudiobook = {
                    viewModel.closeMenu()
                    overlays.openedFromMenu = true
                    overlays.audiobookStep = if (setup.paired || setup.generated != null) AudiobookStep.MANAGE else AudiobookStep.INTRO
                },
                onSettings = {
                    viewModel.closeMenu()
                    overlays.openedFromMenu = true
                    overlays.readerSettings = true
                },
                onSessionWords = {
                    viewModel.closeMenu()
                    overlays.openedFromMenu = true
                    overlays.sessionShown = true
                },
                onCloseBook = viewModel::closeBook,
                onSetShowProgress = {
                    // ttu reads the setting when the page loads: the page reloads, in place.
                    viewModel.ttuLibrary.writeSettings(ReaderSettings.progressStorage(it))
                    settingsVersion++
                    viewModel.closeMenu()
                    viewModel.ttuLibrary.reload()
                },
                onDismiss = viewModel::closeMenu,
            )
            }
        }
        PageTheme(container, bookBackground.takeUnless { atLibrary }) {
            ReaderAudiobookDialogs(setup, audio, current, overlays, container, scope, jumpSnackbar, atLibrary, backToMenu)
            ReaderBookSheets(overlays, current, container, scope, jumpSnackbar, jumper, bookText, atLibrary, backToMenu, viewModel::openMenu)
        }
        if (overlays.reviewShown) {
            val libraryState by library.uiState.collectAsStateWithLifecycle()
            ReviewScreen(
                continueBook = libraryState.readNext() as? ReadNext.Continue,
                onClose = { overlays.reviewShown = false },
                onOpenDictionaries = {
                    overlays.reviewShown = false
                    overlays.ankiSettingsShown = false
                    tab = HomeTab.SETTINGS
                    overlays.dictionariesShown = true
                },
                onOpenBook = { id, position ->
                    overlays.reviewShown = false
                    overlays.openAt = position?.let { id to it }
                    library.open(id)
                },
                openable = openable,
                onOpenManga = { place ->
                    overlays.reviewShown = false
                    openMangaAt(place)
                },
                onWait = { overlays.reviewWaitsSince = System.currentTimeMillis() },
            )
        }
        if (overlays.readerSettings) {
            // On top of everything; closing it reloads the reader if anything changed.
            ReaderSettingsScreen(
                // To the page, not to the menu: what was changed is to be seen.
                onClose = { overlays.readerSettings = false },
                pageInSight = pageLook,
                onShowAll = { overlays.allReaderSettings = true },
                onOpenedAll = { overlays.readerSettings = false },
            )
        }
        SwipeableSnackbarHost(
            jumpSnackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .then(if (bookBottom > 0.dp) Modifier.padding(bottom = bookBottom) else Modifier.navigationBarsPadding())
                // The page's foot stays free: it opens the menu, and the first hints speak of it.
                .padding(bottom = if (turnHint || !atLibrary) HINT_ABOVE_EDGE else 0.dp),
        )
        // Above the home screen's navigation bar.
        if (atLibrary && !mangaOpen) {
            // And of "Continue reading", what is wanted most after closing a book.
            val shelf by library.uiState.collectAsStateWithLifecycle()
            val bubble = if (shelf.continueBook != null) ABOVE_CONTINUE else 0.dp
            SwipeableSnackbarHost(sessionSnackbar, modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 80.dp + ABOVE_TOOLBAR + bubble))
        }
        }
    }
}

/**
 * Status and navigation bar icons dark on a light [background] and light on a dark one, while
 * there is one (a book on screen); otherwise as the app's theme set them.
 */
@Composable
private fun BarIcons(background: Color?) {
    val view = LocalView.current
    val uiMode = LocalConfiguration.current.uiMode
    val eInk by LocalHonmaniContainer.current.appearanceSettings.eInk.collectAsStateWithLifecycle()
    DisposableEffect(view, background, uiMode, eInk) {
        val window = view.context.findActivity()?.window
        if (background == null || window == null) return@DisposableEffect onDispose {}
        val controller = WindowCompat.getInsetsController(window, view)
        val light = background.luminance() > 0.5f
        controller.isAppearanceLightStatusBars = light
        controller.isAppearanceLightNavigationBars = light
        onDispose {
            controller.isAppearanceLightStatusBars = darkBarIcons(uiMode, eInk)
            controller.isAppearanceLightNavigationBars = darkBarIcons(uiMode, eInk)
        }
    }
}

/**
 * Hides the status and navigation bars while [hidden] (immersive mode, over a book); a swipe
 * from the screen edge shows them for a moment without moving the page. They come back when
 * [hidden] ends, and are hidden again after the app was in the background.
 */
@Composable
private fun ImmersiveBars(hidden: Boolean) {
    val view = LocalView.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(view, lifecycle, hidden) {
        val window = view.context.findActivity()?.window
        if (!hidden || window == null) return@DisposableEffect onDispose {}
        val controller = WindowCompat.getInsetsController(window, view)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) controller.hide(WindowInsetsCompat.Type.systemBars())
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }
}

internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** The room an immersive book keeps clear: the display cutout and the keyboard, never the bars. */
private val bookInsets: WindowInsets
    @Composable get() = WindowInsets.displayCutout.union(WindowInsets.ime)

/** Room for the match pill between the looked-up word and the lookup panel. */
private val ABOVE_PANEL = 64.dp
private const val PAGE_SHIFT_MS = 180

/** Empty placeholder state used to keep LookupPanel's shell composed while hidden. */
private val WARM_PANEL_STATE = LookupPanelState.Results(
    tap = TapLookup("", "", 0),
    groups = emptyList(),
    highlight = Highlight(0L, 0),
)

/** Height of ttu's page footer, in dp (CSS px), above the read-aloud bar. */
internal val FOOTER_HEIGHT = 32.dp

/** ttu's book list, which the tabs cover. */
private const val LIBRARY_PATH = "/manage"

/** Room for a tap at the bottom edge below a hint (about the "medium" edge zone of `tap-bridge.js` minus the bar). */
private val HINT_ABOVE_EDGE = 48.dp


/** The panel leaves most of the page visible. */

/** How long a tip stays at least, however fast the pages turn. */
private const val TIP_READ_MS = 2_500L

/** What a reader new to the app has to know in a book, one at a time and out of the way of the lookup panel. */
@Composable
private fun FirstBookHints(
    /** A book page is on screen, no panel over it. */
    inBook: Boolean,
    wordSaved: Boolean,
    turnHint: Boolean,
    onTurnHintDone: () -> Unit,
    /** The characters before the page on screen. */
    position: Long,
    settings: ReaderSettings,
    snackbar: SnackbarHostState,
    onOpenMenu: () -> Unit,
) {
    val container = LocalHonmaniContainer.current
    val pageTurned = position > 0
    val here by rememberUpdatedState(position)
    // Reading on is an answer, too: a tip must not cover the next page as well.
    suspend fun untilNextPage(message: String, actionLabel: String? = null): SnackbarResult = coroutineScope {
        val reading = launch {
            delay(TIP_READ_MS)
            val shownAt = here
            snapshotFlow { here }.first { it != shownAt }
            snackbar.currentSnackbarData?.takeIf { it.visuals.message == message }?.dismiss()
        }
        snackbar.showSnackbar(message, actionLabel, withDismissAction = true, duration = SnackbarDuration.Long).also { reading.cancel() }
    }
    val turn = stringResource(
        when {
            !settings.paginated -> Res.string.reader_turn_hint_scroll
            settings.vertical -> Res.string.reader_turn_hint_vertical
            else -> Res.string.reader_turn_hint_horizontal
        },
    )
    val menu = stringResource(Res.string.reader_menu_hint)
    val openMenu = stringResource(Res.string.reader_menu_hint_open)
    val saved = stringResource(Res.string.reader_saved_hint)
    val onlyStarred = stringResource(Res.string.review_lookups_starred)
    val starredNow = stringResource(Res.string.reader_only_starred)
    var lookedUp by rememberSaveable { mutableStateOf(false) }
    var turnShown by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(wordSaved) { if (wordSaved) lookedUp = true }
    LaunchedEffect(inBook, turnHint, pageTurned) {
        if (!inBook) return@LaunchedEffect
        if (lookedUp && container.savedWordsHint.take()) {
            // Who wants to pick the words says so here, before the book fills with colour.
            val reviews = container.reviewSettings
            val asks = !reviews.askedLookups.value && !reviews.newStarredOnly.value
            if (untilNextPage(saved, onlyStarred.takeIf { asks }) == SnackbarResult.ActionPerformed) {
                reviews.answerLookups(onlyStarred = true)
                untilNextPage(starredNow)
            }
        }
        if (!turnHint) return@LaunchedEffect
        if (!pageTurned) {
            // Whoever closed it, or looked up a word with it on screen, has read it.
            if (turnShown) return@LaunchedEffect
            turnShown = true
            snackbar.showSnackbar(turn, withDismissAction = true, duration = SnackbarDuration.Indefinite)
            // Turning the page ends this effect; whoever comes here closed it by hand, and it names the menu as well.
            onTurnHintDone()
            return@LaunchedEffect
        }
        // The banner lies over the edge it speaks of.
        val shown = untilNextPage(menu, openMenu)
        onTurnHintDone()
        if (shown == SnackbarResult.ActionPerformed) onOpenMenu()
    }
}
