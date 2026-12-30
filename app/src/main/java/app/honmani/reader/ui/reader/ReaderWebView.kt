package app.honmani.reader.ui.reader

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.res.AssetManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Rect
import android.net.Uri
import android.os.Looper
import android.os.SystemClock
import android.view.ActionMode
import android.view.KeyEvent
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.webkit.ConsoleMessage
import android.webkit.RenderProcessGoneDetail
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.webkit.JavaScriptReplyProxy
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import app.honmani.reader.HonmaniApplication
import app.honmani.reader.HonmaniActivity
import app.honmani.reader.data.ai.AiSentenceContext
import app.honmani.reader.data.words.Sentences
import app.honmani.reader.data.words.WordMark
import app.honmani.reader.data.words.WordMarksMode
import app.honmani.reader.diagnostics.ReaderDiagnostics
import app.honmani.reader.platform.HonmaniLog
import app.honmani.reader.sharedui.platform.Messages
import app.honmani.reader.ui.theme.Haptic
import app.honmani.reader.ui.theme.LocalBookColors
import app.honmani.reader.ui.theme.ViewHaptics
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive

/**
 * Origin the bundled ッツ Ebook Reader is served from (WebViewAssetLoader's default domain).
 * ttu's IndexedDB library is tied to it. Must match `basePath` of `:shared:buildTtu`.
 */
private const val START_URL = "$READER_ORIGIN/manage"

/** Name of the object `tap-bridge.js` posts to. */
private const val BRIDGE_OBJECT = "honmani"

/** How long the reader stays covered at most while a book opens (see `book-shown.js`). ttu's
 * loading circle is hidden, so a large book waits on the library's cover spinner instead.
 */
private const val UNCOVER_TIMEOUT_MS = 6_000L

/** How long ttu's settings stay covered at most while they open. */
private const val UNCOVER_SETTINGS_TIMEOUT_MS = 1_500L

private const val SETTINGS_PATH = "/settings"

/**
 * After the page reports the book shown, the reader stays covered until the WebView has that
 * page ready for its next draw (it can put a page on screen a frame or two after the page drew
 * it), and at most this long, should the WebView never say so.
 */
private const val UNCOVER_SETTLE_MS = 120L

/** How long the screen's orientation is held at most, should a page never report its book shown. */
private const val HOLD_ORIENTATION_MS = 15_000L

/** Until `keep-position.js` has noted the place of a book that has just come on screen, and can bring it back. */
private const val PLACE_NOTED_MS = 1_200L

/** Whether this device's WebView supports what the reader needs (WebView 87+, from 2020). */
fun isReaderWebViewSupported(): Boolean =
    WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT) &&
        WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)

/**
 * Reads the injected document-start scripts once off the main thread ([preloadAsync]) so mounting
 * the reader WebView after the first frame does not perform synchronous APK asset I/O on UI thread.
 */
internal object DocumentStartScripts {
    @Volatile
    private var cached: List<String>? = null
    private val loading = AtomicBoolean(false)

    fun preloadAsync(assets: AssetManager) {
        if (cached != null || !loading.compareAndSet(false, true)) return
        CoroutineScope(Dispatchers.IO).launch {
            runCatching { load(assets) }
        }
    }

    fun get(assets: AssetManager): List<String> = cached ?: load(assets)

    @Synchronized
    private fun load(assets: AssetManager): List<String> {
        cached?.let { return it }
        // Android's ReaderWebView waits for WebView.postVisualStateCallback before uncovering,
        // so book-shown.js does not need an extra requestAnimationFrame here (desktop keeps it).
        val scripts = listOf("window.__honmaniVisualStateCallback = true;") +
            ReaderPolicy.DOCUMENT_START_SCRIPTS.map { script ->
                assets.open(script).bufferedReader().use { it.readText() }
            }
        return scripts.also { cached = it }
    }
}

/**
 * ッツ Ebook Reader in a WebView. Taps on book text arrive in [onLookup], taps on the book away
 * from text in [onDismiss]. [highlight] marks characters from the last tapped one (null for
 * none) in [highlightColor], the accent colour by default. [onBookChanged] reports ttu's id of the open book (null when none is open).
 * [onAtLibraryChanged] reports whether ttu's book list is loaded; the app covers it with
 * its own library, which drives ttu through [ttuLibrary] and has its files served from
 * [booksDir]. Back from ttu's settings or statistics returns to where they were opened, back
 * from a book to the book list (see [ReaderBack]); on the book list, back goes to the caller.
 *
 * Callers must check [isReaderWebViewSupported] first.
 */
@Composable
fun ReaderWebView(
    onLookup: (TapLookup) -> Unit,
    onDismiss: () -> Unit,
    highlight: StateFlow<Highlight?>,
    diagnostics: ReaderDiagnostics,
    ttuLibrary: TtuLibrary,
    booksDir: File,
    onAtLibraryChanged: (Boolean) -> Unit,
    onBookChanged: (ttuId: Long?) -> Unit,
    modifier: Modifier = Modifier,
    /** The reader touched or scrolled the book (for reading time). */
    onActivity: () -> Unit = {},
    /**
     * A page turn in book `ttuId` (ttu's id): characters read up to the new position, and where
     * it is in the book (0 to 1; null if ttu didn't say).
     */
    onPage: (ttuId: Long, characters: Long, progress: Float?) -> Unit = { _, _, _ -> },
    /** The Settings entry in the reader's top bar: Honmani's reader settings, not ttu's page. */
    onOpenSettings: () -> Unit = {},
    /** A tap on the footer along the bottom of the page, or a long swipe up: the app shows its reader menu. */
    onOpenMenu: () -> Unit = {},
    /** Back closed ttu's table of contents (not a tap on an entry): the app may return to its reader menu. */
    onContentsClosedByBack: () -> Unit = {},
    /** A tap on a picture in the book: its bytes (PNG, JPEG, WebP or GIF) for the zoom viewer. */
    onImage: (ByteArray) -> Unit = {},
    /** Each item asks to leave the open book, as back does (to the book list). */
    closeRequests: Flow<Unit> = emptyFlow(),
    /** The book page's background colour (ARGB) changed, for the bars around the reader. */
    onBackground: (Int) -> Unit = {},
    highlightColor: Color = LocalBookColors.current.primary,
    /** The words to mark in each paragraph (`word-marks.js`); null: none can be found. */
    marks: suspend (texts: List<String>, mode: WordMarksMode, knownWords: Boolean, sentences: Boolean, dueMarks: Boolean, isStale: () -> Boolean) -> List<List<WordMark>>? =
        { _, _, _, _, _, _ -> null },
    /** Changes when the reader's words change, so the page asks for its marks again. */
    marksKey: Any? = null,
    /** The volume buttons turn pages while a book is open. */
    volumeKeysTurnPages: Boolean = false,
    /** The lookup panel is open: a volume button then only closes it, the next one turns the page. */
    panelOpen: Boolean = false,
    /** The looked-up word was marked on the page. */
    onMarked: (BridgeMessage.Marked) -> Unit = {},
    /** A long press looks the text up and deselects it, so Android's Copy toolbar is not shown. */
    hideSelectionToolbar: Boolean = false,
    /** The characters that end a sentence, for the page's sentences (`tap-bridge.js`). */
    sentenceEnds: String = Sentences.DEFAULT_ENDS,
    /** The page's highlights message for a book (the ttu id), or null when it has none to draw. */
    highlightsMessage: suspend (Long) -> String? = { null },
    /** Changes when the book's highlights do, so the page gets them again. */
    highlightsKey: Any? = null,
    /** Messages for read aloud's and the audiobook's half of the page (`read-aloud.js`, `audiobook.js`), as JSON, in order. */
    readAloudMessages: Flow<String> = emptyFlow(),
    /** The page's answers for read aloud and the audiobook: [BridgeMessage.ReadAloudSentences], [BridgeMessage.ReadAloudLost], [BridgeMessage.AudiobookLost] and [BridgeMessage.FollowState]. */
    onReadAloud: (BridgeMessage) -> Unit = {},
    /** A book was laid out on screen (also after the page was loaded again, such as for a font change). */
    onBookShown: () -> Unit = {},
    /** The page's renderer died; with the screen off the new WebView has no size (shows no text) until the app is back. */
    onRendererGone: () -> Unit = {},
    /** Registers a lazy surrounding-sentence context fetcher for AI Explain (`tap-bridge.js`). */
    onRegisterContextProvider: (((suspend () -> AiSentenceContext?)?) -> Unit) = {},
    /** Most recently opened book ("Continue reading"), pre-opened in the hidden WebView when idle. */
    prewarmTtuId: Long? = null,
) {
    val currentOnLookup by rememberUpdatedState(onLookup)
    val currentOnMarked by rememberUpdatedState(onMarked)
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val currentOnAtLibraryChanged by rememberUpdatedState(onAtLibraryChanged)
    val currentOnBookChanged by rememberUpdatedState(onBookChanged)
    val currentOnActivity by rememberUpdatedState(onActivity)
    val currentOnPage by rememberUpdatedState(onPage)
    val currentOnOpenSettings by rememberUpdatedState(onOpenSettings)
    val currentOnOpenMenu by rememberUpdatedState(onOpenMenu)
    val currentOnContentsClosedByBack by rememberUpdatedState(onContentsClosedByBack)
    val currentOnImage by rememberUpdatedState(onImage)
    val currentOnBackground by rememberUpdatedState(onBackground)
    val currentPanelOpen by rememberUpdatedState(panelOpen)
    val currentHideToolbar by rememberUpdatedState(hideSelectionToolbar)
    val currentMarks by rememberUpdatedState(marks)
    val currentHighlights by rememberUpdatedState(highlightsMessage)
    val currentOnReadAloud by rememberUpdatedState(onReadAloud)
    val currentOnBookShown by rememberUpdatedState(onBookShown)
    val currentOnRendererGone by rememberUpdatedState(onRendererGone)
    val currentOnRegisterContextProvider by rememberUpdatedState(onRegisterContextProvider)
    val currentHighlightColor by rememberUpdatedState(highlightColor)
    val webViewRef = remember { WebViewRef() }
    DisposableEffect(Unit) {
        currentOnRegisterContextProvider {
            val view = webViewRef.view ?: return@currentOnRegisterContextProvider null
            fetchAiSentenceContext(view)
        }
        onDispose { currentOnRegisterContextProvider(null) }
    }
    var atLibrary by remember { mutableStateOf(true) }
    var inBook by remember { mutableStateOf(false) }
    val parked = remember { ParkedBookState() }
    val scope = rememberCoroutineScope()
    // While a book opens, the caller keeps covering the reader until the book is on screen (or
    // a little while has passed), so ttu's blank page and spinner don't flash up.
    val uncover = remember { arrayOfNulls<Job>(1) }
    // ttu loses the reading place if the page changes size while it lays out the book, so a turn of the phone waits.
    var bookLoading by remember { mutableStateOf(false) }
    HoldOrientation(bookLoading)
    fun uncoverNow() {
        uncover[0]?.cancel()
        uncover[0] = null
        OpenTiming.onScreen()
        if (!atLibrary) currentOnAtLibraryChanged(false)
    }
    fun uncoverAfter(delayMs: Long) {
        uncover[0]?.cancel()
        uncover[0] = scope.launch {
            delay(delayMs)
            uncover[0] = null
            OpenTiming.onScreen()
            if (!atLibrary) currentOnAtLibraryChanged(false)
        }
    }
    /** Uncovers as soon as the shown page is ready for the WebView's next draw (on a phone a few frames, not [UNCOVER_SETTLE_MS]). */
    fun uncoverWhenDrawn() {
        uncoverAfter(UNCOVER_SETTLE_MS)
        val waiting = uncover[0]
        webViewRef.view?.postVisualStateCallback(0L, object : WebView.VisualStateCallback() {
            override fun onComplete(requestId: Long) {
                if (uncover[0] === waiting) uncoverNow()
            }
        })
    }

    // ttu's <input type="file"> (book import, backups, fonts) goes through the system picker.
    var pendingFileCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
    var pendingAllowsMultiple by remember { mutableStateOf(false) }
    val filePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        val selected = if (pendingAllowsMultiple) uris else uris.take(1)
        pendingFileCallback?.onReceiveValue(selected.toTypedArray())
        pendingFileCallback = null
    }

    // A new WebView after the page's renderer died (crashed, or killed by Android for memory):
    // the old one cannot be used again, and without this Android would close the whole app.
    var renderer by remember { mutableIntStateOf(0) }
    // The ttu book on screen, reopened on the new WebView (null while at the library).
    val openBookId = remember { arrayOfNulls<Long>(1) }
    val rendererRestart = remember { RendererRestart() }

    /**
     * Leaves the open book for the library while keeping it parked in the hidden WebView so
     * reopening it skips SvelteKit navigation, DOM building and pagination layout.
     */
    fun leaveToLibrary(view: WebView) {
        val currentId = openBookId[0]
        if (inBook && currentId != null) {
            parked.parkOnLeave(currentId, view.width, view.height)
            atLibrary = true
            inBook = false
            bookLoading = false
            openBookId[0] = null
            uncover[0]?.cancel()
            uncover[0] = null
            // Flush pending bookmark / end-of-book checks, stop timers/wake-lock/auto-scroll and
            // clear overlays/selection/marks before reading progress for the library.
            view.evaluateJavascript("window.honmaniLibrary && honmaniLibrary.park({\"parked\":true,\"flush\":true});", null)
            currentOnAtLibraryChanged(true)
            currentOnBookChanged(null)
            ttuLibrary.requestProgress()
        } else {
            goBack(view)
        }
    }

    BackHandler(enabled = !atLibrary) {
        webViewRef.view?.let { view ->
            backOrCloseContents(view, { currentOnContentsClosedByBack() }) { leaveToLibrary(view) }
        }
    }
    LaunchedEffect(closeRequests) {
        closeRequests.collect {
            if (!atLibrary) webViewRef.view?.let(::leaveToLibrary)
        }
    }

    // ttu turns pages on PageDown and PageUp in every reading mode and direction.
    val activity = LocalActivity.current as? HonmaniActivity
    DisposableEffect(activity, volumeKeysTurnPages && inBook) {
        if (activity != null && volumeKeysTurnPages && inBook) {
            activity.volumePageTurn = { next ->
                if (currentPanelOpen) {
                    currentOnDismiss()
                } else {
                    webViewRef.view?.let { view -> turnPage(view, next) }
                }
            }
        }
        onDispose { activity?.volumePageTurn = null }
    }

    // ttu's settings use the books' accent colour for selected options.
    val accent = LocalBookColors.current.primary
    val onAccent = LocalBookColors.current.onPrimary
    LaunchedEffect(accent, onAccent) {
        ttuLibrary.setAccent(accent.toHex(), onAccent.toHex())
    }

    // Collected rather than passed as a value: a change reaches the page at once, not after the
    // composition that also builds the lookup panel.
    LaunchedEffect(highlight, highlightColor) {
        highlight.collect { shown ->
            val message = if (shown != null) {
                val color = highlightColor.toHex()
                highlightMessage(shown.length, color, shown.tapNumber, shown.fromRubyBase, shown.learning, shown.back)
            } else {
                CLEAR_HIGHLIGHT_MESSAGE
            }
            // Replies go to the page that sent the last message; nothing to clear before that.
            if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
                webViewRef.replyProxy?.postMessage(message)
            }
        }
    }

    // Asked for again after the reader's words or accent changed (also while parked or pre-opened).
    val effectiveMarksKey = marksKey?.let { it to highlightColor }
    val currentEffectiveMarksKey by rememberUpdatedState(effectiveMarksKey)
    val marksResetTracker = remember { MarksResetTracker() }
    // Bumped at every reset: requests asked before it are skipped, the page has forgotten them.
    val marksGeneration = remember { AtomicInteger() }
    LaunchedEffect(effectiveMarksKey) {
        val changed = marksResetTracker.onKeyChanged(effectiveMarksKey)
        if (changed) marksGeneration.incrementAndGet()
        if (changed && WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
            webViewRef.replyProxy?.postMessage(MARKS_RESET_MESSAGE)
        }
    }

    val currentSentenceEnds by rememberUpdatedState(sentenceEnds)
    LaunchedEffect(sentenceEnds) {
        webViewRef.view?.let { sendSentenceEnds(it, sentenceEnds) }
    }

    // The page draws highlights as the app saves them: pushed again for the book it last asked about.
    LaunchedEffect(highlightsKey) {
        val bookId = webViewRef.highlightsBookId ?: return@LaunchedEffect
        val reply = currentHighlights(bookId) ?: return@LaunchedEffect
        if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
            webViewRef.replyProxy?.postMessage(reply)
        }
    }

    LaunchedEffect(readAloudMessages) {
        readAloudMessages.collect { message ->
            if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
                webViewRef.replyProxy?.postMessage(message)
            }
        }
    }

    // Pre-open the most recently read ("Continue reading") book in the hidden WebView when idle
    // at the library so opening it is instant and /b's route/fonts are warm for any other book.
    val knownBookIds by ttuLibrary.knownBookIds.collectAsStateWithLifecycle()
    LaunchedEffect(prewarmTtuId, atLibrary, knownBookIds) {
        val id = prewarmTtuId ?: return@LaunchedEffect
        if (!atLibrary || id !in knownBookIds) return@LaunchedEffect
        if (parked.bookId != null || parked.pendingOpenId != null) return@LaunchedEffect
        delay(PREOPEN_IDLE_MS)
        val view = webViewRef.view ?: return@LaunchedEffect
        if (!atLibrary || parked.bookId != null || parked.pendingOpenId != null) return@LaunchedEffect
        if (view.width <= 0 || view.height <= 0 || !ttuLibrary.isIdle()) return@LaunchedEffect
        parked.startPreopen(id)
        view.evaluateJavascript("window.honmaniLibrary && honmaniLibrary.preopen({\"ttuId\":$id});", null)
    }

    key(renderer) {
        AndroidView(
            modifier = modifier,
            factory = { context ->
                createReaderWebView(
                    context = context,
                    scope = scope,
                    startUrl = if (renderer == 0) START_URL else rendererRestart.startUrl(openBookId[0], SystemClock.elapsedRealtime(), START_URL),
                    onRenderProcessGone = {
                        currentOnRendererGone()
                        renderer++
                    },
                    // Only over a book: ttu's own pages keep their text fields' Paste and Select all.
                    hideSelectionToolbar = { currentHideToolbar && inBook },
                    sentenceEnds = { currentSentenceEnds },
                    onMessage = { message, replyProxy ->
                        webViewRef.replyProxy = replyProxy
                        when (message) {
                            is BridgeMessage.Lookup -> currentOnLookup(message.tap)
                            is BridgeMessage.Marked -> currentOnMarked(message)
                            BridgeMessage.Dismiss -> currentOnDismiss()
                            // Like a volume button: the first one only closes an open lookup panel.
                            is BridgeMessage.TurnPage ->
                                if (currentPanelOpen) currentOnDismiss() else webViewRef.view?.let { turnPage(it, message.next) }
                            is BridgeMessage.Library -> {
                                val libraryMessage = message.message
                                val allow = libraryMessage !is LibraryMessage.Finished ||
                                    parked.acceptsFinished(libraryMessage.id, atLibrary)
                                if (allow) ttuLibrary.onMessage(libraryMessage)
                            }
                            is BridgeMessage.BookShown -> {
                                val view = webViewRef.view
                                val active = parked.onBookShown(message.id, atLibrary, view?.width ?: 0, view?.height ?: 0)
                                if (active && (openBookId[0] == null || message.id == openBookId[0])) {
                                    OpenTiming.step("laid out")
                                    currentOnBookShown()
                                    scope.launch {
                                        delay(PLACE_NOTED_MS)
                                        bookLoading = false
                                    }
                                    if (uncover[0] != null) uncoverWhenDrawn()
                                }
                            }
                            BridgeMessage.SettingsShown ->
                                if (uncover[0] != null) uncoverWhenDrawn()
                            is BridgeMessage.ReadAloudSentences, is BridgeMessage.ReadAloudLost, is BridgeMessage.AudiobookLost, is BridgeMessage.FollowState -> currentOnReadAloud(message)
                            BridgeMessage.Activity -> if (!atLibrary) currentOnActivity()
                            // Predefined effects: follow the system's touch-feedback setting, need no permission.
                            BridgeMessage.LongPressMark -> webViewRef.view?.let { ViewHaptics.forView(it).perform(Haptic.LongPress) }
                            BridgeMessage.LongPressExtend -> webViewRef.view?.let { ViewHaptics.forView(it).perform(Haptic.HandleMove) }
                            is BridgeMessage.Position ->
                                if (parked.acceptsPosition(message.id, atLibrary)) {
                                    currentOnPage(message.id, message.characters, message.progress)
                                }
                            BridgeMessage.OpenSettings -> currentOnOpenSettings()
                            BridgeMessage.OpenMenu -> currentOnOpenMenu()
                            is BridgeMessage.Image -> currentOnImage(message.bytes)
                            // A swipe on the page behind an open lookup panel does nothing.
                            BridgeMessage.OpenMenuBySwipe -> if (!currentPanelOpen) currentOnOpenMenu()
                            BridgeMessage.Escape, BridgeMessage.Search -> Unit
                            is BridgeMessage.Background -> currentOnBackground(message.color)
                            is BridgeMessage.HighlightsRequest -> {
                                webViewRef.highlightsBookId = message.bookId
                                scope.launch {
                                    val reply = try {
                                        currentHighlights(message.bookId)
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        HonmaniLog.w("Honmani.reader", "Highlights for the page failed", e)
                                        null
                                    } ?: return@launch
                                    if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
                                        replyProxy.postMessage(reply)
                                    }
                                }
                            }
                            is BridgeMessage.Marks -> {
                                marksResetTracker.onMarksRequest(currentEffectiveMarksKey)
                                val generation = marksGeneration.get()
                                scope.launch {
                                    val stale = { marksGeneration.get() != generation }
                                    // A stale request needs no answer: the reset made the page forget it.
                                    // Otherwise null (no dictionary) still answers, with no marks, so the
                                    // page drops its pending entry.
                                    // A failure answers like null, so the page still drops its pending entry.
                                    val found = try {
                                        currentMarks(message.blocks.map { it.text }, message.mode, message.knownFurigana, message.unknownSentences, message.dueMarks, stale)
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        HonmaniLog.w("Honmani.reader", "Marks for the page failed", e)
                                        null
                                    }
                                    if (stale()) return@launch
                                    val reply = marksReply(message, found.orEmpty(), currentHighlightColor.toHex())
                                    if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
                                        replyProxy.postMessage(reply)
                                    }
                                }
                            }
                        }
                    },
                    diagnostics = diagnostics,
                    ttuLibrary = ttuLibrary,
                    booksDir = booksDir,
                    onPageReloaded = {
                        parked.onPageReloaded()
                    },
                    onOpenBook = { view, ttuId ->
                        val currentUri = view.url?.toUri()
                        val sameUrl = currentUri?.path == TtuLibrary.BOOK_PATH &&
                            currentUri.getQueryParameter("id")?.toLongOrNull() == ttuId
                        when (parked.openAction(ttuId, atLibrary, view.width, view.height, sameUrl)) {
                            ParkedOpenAction.REUSE -> {
                                atLibrary = false
                                inBook = true
                                bookLoading = false
                                openBookId[0] = ttuId
                                view.evaluateJavascript("window.honmaniLibrary && honmaniLibrary.park({\"parked\":false});", null)
                                OpenTiming.step("page changed")
                                OpenTiming.step("laid out")
                                currentOnBookChanged(ttuId)
                                currentOnBookShown()
                                // Push fresh highlights even if all highlights were deleted while parked
                                // (highlightsKey stays emptyList() -> emptyList() and would not fire).
                                webViewRef.highlightsBookId = ttuId
                                scope.launch {
                                    val reply = try {
                                        currentHighlights(ttuId)
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        HonmaniLog.w("Honmani.reader", "Highlights refresh failed", e)
                                        null
                                    } ?: return@launch
                                    if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
                                        webViewRef.replyProxy?.postMessage(reply)
                                    }
                                }
                                uncoverWhenDrawn()
                            }
                            ParkedOpenAction.CLAIM_PENDING -> {
                                atLibrary = false
                                inBook = true
                                bookLoading = true
                                openBookId[0] = ttuId
                                view.evaluateJavascript("window.honmaniLibrary && honmaniLibrary.park({\"parked\":false});", null)
                                OpenTiming.step("page changed")
                                uncoverAfter(UNCOVER_TIMEOUT_MS)
                                currentOnBookChanged(ttuId)
                            }
                            ParkedOpenAction.RELOAD_SAME_URL -> {
                                view.loadUrl("$READER_ORIGIN${TtuLibrary.BOOK_PATH}?id=$ttuId")
                            }
                            ParkedOpenAction.NAVIGATE -> {
                                view.evaluateJavascript(
                                    "window.honmaniLibrary && (honmaniLibrary.park({\"parked\":false}), honmaniLibrary.open({\"ttuId\":$ttuId}));",
                                    null,
                                )
                            }
                        }
                    },
                    onBookInvalidated = { view, ttuId, unload ->
                        if (parked.invalidate(ttuId, unload, atLibrary)) {
                            view.evaluateJavascript(
                                "window.honmaniLibrary && (honmaniLibrary.park({\"parked\":false}), honmaniLibrary.navigate({\"path\":\"/manage\"}));",
                                null,
                            )
                        }
                    },
                    atLibrary = { atLibrary },
                    onPathChanged = { path, bookId ->
                        // Background pre-open of a parked book: keep the library shown and quiet.
                        if (parked.isBackgroundPreopenRoute(atLibrary, bookId)) {
                            return@createReaderWebView
                        }
                        val wasAtLibrary = atLibrary
                        atLibrary = path in ReaderBack.LIBRARY_PATHS
                        inBook = !atLibrary && bookId != null
                        if (bookId != openBookId[0]) bookLoading = !atLibrary && bookId != null
                        openBookId[0] = if (atLibrary) null else bookId
                        parked.onRouteEntered(atLibrary, path, bookId, SETTINGS_PATH)
                        when {
                            wasAtLibrary && !atLibrary && bookId != null -> {
                                OpenTiming.step("page changed")
                                uncoverAfter(UNCOVER_TIMEOUT_MS)
                            }
                            // ttu's settings likewise stay covered until drawn, or the book list shows.
                            wasAtLibrary && path == SETTINGS_PATH -> uncoverAfter(UNCOVER_SETTINGS_TIMEOUT_MS)
                            // Another report for the page still opening: stays covered until shown.
                            uncover[0] != null && (bookId != null || path == SETTINGS_PATH) -> Unit
                            else -> {
                                uncover[0]?.cancel()
                                uncover[0] = null
                                currentOnAtLibraryChanged(atLibrary)
                            }
                        }
                        currentOnBookChanged(if (atLibrary) null else bookId)
                        if (atLibrary) ttuLibrary.requestProgress()
                    },
                    onShowFileChooser = { callback, allowsMultiple ->
                        // The WebView never opens a second chooser before answering the first.
                        pendingFileCallback?.onReceiveValue(null)
                        pendingFileCallback = callback
                        pendingAllowsMultiple = allowsMultiple
                        // ttu's accept lists mix extensions and MIME types, and file managers often
                        // report EPUBs as octet-stream, so show everything; ttu validates the file.
                        filePicker.launch(arrayOf("*/*"))
                    },
                ).also { webViewRef.view = it }
            },
            onRelease = { view ->
                ttuLibrary.detach()
                pendingFileCallback?.onReceiveValue(null)
                pendingFileCallback = null
                view.destroy()
                // After a renderer loss the new WebView may already be in place.
                if (webViewRef.view === view) {
                    webViewRef.view = null
                    webViewRef.replyProxy = null
                }
            },
        )
    }
}

/** Keeps the screen the way up it is while [held], at most [HOLD_ORIENTATION_MS]; then it turns as the phone is held. */
@Composable
private fun HoldOrientation(held: Boolean) {
    val activity = LocalActivity.current ?: return
    LaunchedEffect(activity, held) {
        if (!held) return@LaunchedEffect
        val before = activity.requestedOrientation
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LOCKED
        try {
            delay(HOLD_ORIENTATION_MS)
        } finally {
            activity.requestedOrientation = before
        }
    }
}

/** `#RRGGBB`, as CSS takes it. */
private fun Color.toHex(): String = "#%06X".format(toArgb() and 0xFFFFFF)

/**
 * A WebView whose text selection toolbar (Translate, Copy, Select all) can be emptied, which
 * hides it: a long press is looked up and deselected by `tap-bridge.js` and the panel copies.
 */
private class ReaderWebViewWithoutToolbar(
    context: Context,
    private val hideToolbar: () -> Boolean,
) : WebView(context) {
    override fun startActionMode(callback: ActionMode.Callback, type: Int): ActionMode? {
        if (!hideToolbar()) return super.startActionMode(callback, type)
        val inner = callback
        val emptied = object : ActionMode.Callback2() {
            override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean =
                inner.onCreateActionMode(mode, menu).also { menu.clear() }

            override fun onPrepareActionMode(mode: ActionMode, menu: Menu): Boolean =
                inner.onPrepareActionMode(mode, menu).also { menu.clear() }

            override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean =
                inner.onActionItemClicked(mode, item)

            override fun onDestroyActionMode(mode: ActionMode) = inner.onDestroyActionMode(mode)

            override fun onGetContentRect(mode: ActionMode, view: View, outRect: Rect) {
                (inner as? ActionMode.Callback2)?.onGetContentRect(mode, view, outRect)
                    ?: super.onGetContentRect(mode, view, outRect)
            }
        }
        return super.startActionMode(emptied, type)
    }
}

private const val PREOPEN_IDLE_MS = 250L

private class WebViewRef {
    var view: WebView? = null

    /** Channel back to the page that sent the last bridge message. */
    var replyProxy: JavaScriptReplyProxy? = null

    /** The book (ttu id) the page last asked highlights for. */
    var highlightsBookId: Long? = null
}

@SuppressLint("SetJavaScriptEnabled")
private fun createReaderWebView(
    context: Context,
    scope: CoroutineScope,
    startUrl: String,
    onMessage: (BridgeMessage, JavaScriptReplyProxy) -> Unit,
    diagnostics: ReaderDiagnostics,
    ttuLibrary: TtuLibrary,
    booksDir: File,
    onPageReloaded: () -> Unit,
    onOpenBook: (WebView, Long) -> Unit,
    onBookInvalidated: (WebView, Long?, Boolean) -> Unit,
    atLibrary: () -> Boolean,
    onPathChanged: (path: String, ttuBookId: Long?) -> Unit,
    onShowFileChooser: (ValueCallback<Array<Uri>>, allowsMultiple: Boolean) -> Unit,
    onRenderProcessGone: () -> Unit,
    hideSelectionToolbar: () -> Boolean,
    sentenceEnds: () -> String,
): WebView {
    val debuggable = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
    WebView.setWebContentsDebuggingEnabled(debuggable)

    // Handlers are tried in order; ttu's handles everything else.
    val assetLoader = WebViewAssetLoader.Builder()
        .addPathHandler(TtuLibrary.BOOK_FILES_PATH, BookPathHandler(booksDir))
        .addPathHandler(
            TtuLibrary.FONT_FILES_PATH,
            FontPathHandler((context.applicationContext as HonmaniApplication).container.fontsDir),
        )
        .addPathHandler("/", TtuPathHandler(context.assets))
        .build()

    return ReaderWebViewWithoutToolbar(context, hideSelectionToolbar).apply {
        // Behind the page before ttu paints it: black in dark mode (ttu's black theme), not white.
        val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
            Configuration.UI_MODE_NIGHT_YES && !(context.applicationContext as HonmaniApplication).container.appearanceSettings.eInk.value
        setBackgroundColor(if (night) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.allowFileAccess = false
        // Books and fonts come through the asset loader, and ttu's file picker hands over its
        // selection itself: the page never loads content:// URLs.
        settings.allowContentAccess = false
        // The reader is local: everything on its origin comes from the APK (intercepted
        // requests are not network loads), and nothing else may load.
        settings.blockNetworkLoads = true

        webViewClient = ReaderWebViewClient(
            assetLoader,
            diagnostics,
            ttuLibrary,
            onPageReloaded,
            onOpenBook,
            onBookInvalidated,
            atLibrary,
            onPathChanged,
            onRenderProcessGone,
            sentenceEnds,
        )
        webChromeClient = object : WebChromeClient() {
            override fun onConsoleMessage(message: ConsoleMessage): Boolean {
                diagnostics.log(
                    "${message.messageLevel()} ${message.sourceId().substringAfterLast('/')}:" +
                        "${message.lineNumber()} ${message.message()}",
                )
                return true
            }

            override fun onShowFileChooser(
                webView: WebView,
                filePathCallback: ValueCallback<Array<Uri>>,
                fileChooserParams: WebChromeClient.FileChooserParams,
            ): Boolean {
                val mode = fileChooserParams.mode
                if (mode == WebChromeClient.FileChooserParams.MODE_SAVE) return false
                onShowFileChooser(
                    filePathCallback,
                    mode == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE,
                )
                return true
            }
        }

        // Callers check isReaderWebViewSupported(); the local checks keep lint's
        // RequiresFeature check satisfied.
        val allowedOrigins = setOf(READER_ORIGIN)
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            for (source in DocumentStartScripts.get(context.assets)) {
                WebViewCompat.addDocumentStartJavaScript(this, source, allowedOrigins)
            }
        }
        if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
            val order = MessageOrder(scope)
            WebViewCompat.addWebMessageListener(
                this,
                BRIDGE_OBJECT,
                allowedOrigins,
            ) { _, message, _, isMainFrame, replyProxy ->
                val data = message.data
                if (!isMainFrame) return@addWebMessageListener
                if (data != null && BridgeMessage.isPicture(data)) {
                    // A picture is up to 3 MB of text: parsed off the main thread, handed on back on it,
                    // in order with the messages after it.
                    order.later({ withContext(Dispatchers.Default) { BridgeMessage.parse(data) } }) { onMessage(it, replyProxy) }
                } else {
                    BridgeMessage.parse(data)?.let { order.now { onMessage(it, replyProxy) } }
                }
            }
        }

        loadUrl(startUrl)
    }
}

/** Tells the page what ends a sentence; every page load needs it again. */
private fun sendSentenceEnds(view: WebView, ends: String) {
    view.evaluateJavascript("window.honmaniSentenceEnds = ${JsonPrimitive(ends)};", null)
}

/** Lazily reads up to 3 before/after sentences from `tap-bridge.js` when the user invokes AI Explain. */
private suspend fun fetchAiSentenceContext(view: WebView): AiSentenceContext? = withContext(Dispatchers.Main) {
    if (!view.isAttachedToWindow) return@withContext null
    val raw = suspendCancellableCoroutine<String?> { cont ->
        view.evaluateJavascript("window.honmaniTapBridge ? window.honmaniTapBridge.getContext(3, 3) : null") { value ->
            if (cont.isActive) cont.resume(value)
        }
    } ?: return@withContext null
    parseAiSentenceContext(raw)
}

/** Sends PageDown (next) or PageUp to the page, as a keyboard would. */
private fun turnPage(view: WebView, next: Boolean) {
    val code = if (next) KeyEvent.KEYCODE_PAGE_DOWN else KeyEvent.KEYCODE_PAGE_UP
    view.requestFocus()
    view.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
    view.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
}

/** Back closes ttu's table of contents or reader bar when one is open (`reader-menu.js`), else runs [onLeave]. */
private fun backOrCloseContents(view: WebView, onContentsClosed: () -> Unit, onLeave: () -> Unit) {
    // The table of contents first, then ttu's reader bar (and its dropdown), then the book.
    val script = "window.honmaniReaderMenu ? (honmaniReaderMenu.closeContents() ? 'contents' : " +
        "honmaniReaderMenu.closeBar() ? 'bar' : '') : '';"
    view.evaluateJavascript(script) { closed ->
        when (closed) {
            "\"contents\"" -> onContentsClosed()
            "\"bar\"" -> Unit
            else -> if (view.isAttachedToWindow) onLeave()
        }
    }
}

/** Handles back anywhere but on ttu's book list; see [ReaderBack.from]. */
private fun goBack(view: WebView) {
    val history = view.copyBackForwardList()
    val paths = (0 until history.size).map { history.getItemAtIndex(it).url.toUri().path.orEmpty() }
    when (val back = ReaderBack.from(paths, history.currentIndex)) {
        is ReaderBack.Step -> {
            // Asked of the page, not of the WebView: Chromium's back skips entries a page added
            // without a tap inside it, and books open from the native library (no tap in the
            // page), so WebView.goBackOrForward did nothing for the first book after start.
            val client = view.webViewClient as? ReaderWebViewClient
            val routes = client?.routeChanges
            view.evaluateJavascript("history.go(${back.steps});", null)
            view.postDelayed({
                // The page did not move (busy or broken): reload the book list instead.
                if (view.isAttachedToWindow && client != null && client.routeChanges == routes) {
                    view.loadUrl(START_URL)
                }
            }, BACK_FALLBACK_MS)
        }
        ReaderBack.LoadLibrary -> view.loadUrl(START_URL)
    }
}

/** How long a history step from [goBack] may take before the book list is loaded instead. */
private const val BACK_FALLBACK_MS = 1_500L

private class ReaderWebViewClient(
    private val assetLoader: WebViewAssetLoader,
    private val diagnostics: ReaderDiagnostics,
    private val ttuLibrary: TtuLibrary,
    private val onPageReloaded: () -> Unit,
    private val onOpenBook: (WebView, Long) -> Unit,
    private val onBookInvalidated: (WebView, Long?, Boolean) -> Unit,
    private val atLibrary: () -> Boolean,
    private val onPathChanged: (path: String, ttuBookId: Long?) -> Unit,
    private val onRenderProcessGone: () -> Unit,
    private val sentenceEnds: () -> String,
) : WebViewClient() {
    /** Counts route changes, so [goBack] can tell whether a history step happened. */
    var routeChanges = 0
        private set

    override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
        onPageReloaded()
        ttuLibrary.detach()
    }

    override fun onPageFinished(view: WebView, url: String?) {
        sendSentenceEnds(view, sentenceEnds())
        ttuLibrary.attach(
            object : TtuPage {
                override fun evaluate(script: String) = onMainThread { view.evaluateJavascript(script, null) }

                override fun load(path: String) = onMainThread { view.loadUrl(READER_ORIGIN + path) }

                // Reloaded where it is, a parked book would come up as if the reader had opened it.
                override fun reload() = if (atLibrary()) onMainThread { view.loadUrl(START_URL) } else super.reload()

                override fun openBook(ttuId: Long) = onMainThread { onOpenBook(view, ttuId) }

                override fun onBookInvalidated(ttuId: Long?, unload: Boolean) =
                    onMainThread { onBookInvalidated(view, ttuId, unload) }

                // WebView throws (and the app closes) when called from another thread.
                private fun onMainThread(action: () -> Unit) {
                    if (Looper.myLooper() == Looper.getMainLooper()) action() else view.post(action)
                }
            },
        )
        if (url?.toUri()?.path.orEmpty() in ReaderBack.LIBRARY_PATHS) ttuLibrary.requestProgress()
    }

    override fun shouldInterceptRequest(
        view: WebView,
        request: WebResourceRequest,
    ): WebResourceResponse? = assetLoader.shouldInterceptRequest(request.url)

    /**
     * Links that leave the reader origin open in the user's browser, only when tapped: a page
     * leaving on its own (a script in a book) could otherwise carry data out in the address.
     */
    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
        val url = request.url
        when (ReaderPolicy.navigation(url.scheme, url.host, request.hasGesture())) {
            Navigation.LOAD -> return false
            Navigation.BLOCK_WITHOUT_TAP ->
                diagnostics.log("blocked a navigation without a tap to ${url.scheme}://${url.host}")
            Navigation.OPEN_EXTERNALLY -> try {
                view.context.startActivity(
                    Intent(Intent.ACTION_VIEW, url).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            } catch (_: ActivityNotFoundException) {
                // No browser installed; ignore the link.
            }
            Navigation.BLOCK -> Unit
        }
        return true
    }

    /** The page's renderer died: the reader starts again on a new WebView, at the open book (see [RendererRestart]). */
    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
        diagnostics.log("renderer gone (crashed: ${detail.didCrash()})")
        onRenderProcessGone()
        return true
    }

    /** ttu is a single-page app; this runs whenever it changes route. */
    override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
        routeChanges++
        val uri = url?.toUri()
        val path = uri?.path.orEmpty()
        diagnostics.log("route $path")
        val bookId = if (path == TtuLibrary.BOOK_PATH) uri?.getQueryParameter("id")?.toLongOrNull() else null
        onPathChanged(path, bookId)
        if (path == TtuLibrary.BOOK_PATH) {
            view.postDelayed({ snapshotBook(view) }, ReaderDiagnostics.SNAPSHOT_DELAY_MS)
        }
    }

    private fun snapshotBook(view: WebView) {
        // The reader may have been closed (and the WebView destroyed) in the meantime.
        if (!view.isAttachedToWindow || view.url?.toUri()?.path != TtuLibrary.BOOK_PATH) return
        view.evaluateJavascript(ReaderDiagnostics.BOOK_SNAPSHOT_SCRIPT) { result ->
            // evaluateJavascript returns the value as JSON; the script returns a string.
            diagnostics.bookSnapshot = runCatching {
                (Json.parseToJsonElement(result) as JsonPrimitive).content
            }.getOrDefault(result)
        }
    }
}
