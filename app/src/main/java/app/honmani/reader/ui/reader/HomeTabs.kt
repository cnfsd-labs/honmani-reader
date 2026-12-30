package app.honmani.reader.ui.reader

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.honmani.reader.AppContainer
import app.honmani.reader.data.library.BookEntity
import app.honmani.reader.data.review.NewWords
import app.honmani.reader.data.review.ReviewScope
import app.honmani.reader.data.review.ReviewWord
import app.honmani.reader.data.words.MangaPlace
import app.honmani.reader.diagnostics.ReaderDiagnostics
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_share_diagnostics
import app.honmani.reader.ui.HomeNavigationBar
import app.honmani.reader.ui.HomeNavigationRail
import app.honmani.reader.ui.HomeTab
import app.honmani.reader.ui.library.AddBookStart
import app.honmani.reader.ui.library.LibraryScreen
import app.honmani.reader.ui.library.LibraryViewModel
import app.honmani.reader.ui.library.readNext
import app.honmani.reader.ui.progress.ProgressTab
import app.honmani.reader.ui.review.ReadNext
import app.honmani.reader.ui.review.ReviewScopeChoice
import app.honmani.reader.ui.settings.SettingsScreen
import app.honmani.reader.ui.theme.LocalMotionEnabled
import app.honmani.reader.ui.theme.motionTween
import app.honmani.reader.ui.words.OpenablePlaces
import app.honmani.reader.ui.words.WordPlace
import app.honmani.reader.ui.words.WordsScreen
import org.jetbrains.compose.resources.stringResource

/**
 * The Library, Words, Progress and Settings tabs, shown over ttu's book list while no book is open.
 * [dueToday] are the words with a review due (the badge on Words).
 */
@Composable
internal fun HomeTabs(
    tabState: MutableState<HomeTab>,
    focusSearchState: MutableState<Boolean>,
    addBookOnStartState: MutableState<AddBookStart?>,
    overlays: ReaderOverlays,
    library: LibraryViewModel,
    container: AppContainer,
    diagnostics: ReaderDiagnostics,
    dueToday: List<ReviewWord>,
    reviewNew: NewWords,
    reviewScope: ReviewScope,
    reviewBooks: List<BookEntity>,
    onOpenMangaSeries: (String) -> Unit = {},
    onOpenMangaChapter: (seriesId: String, chapterKey: String) -> Unit = { _, _ -> },
    openable: OpenablePlaces = OpenablePlaces(),
    onOpenManga: (MangaPlace) -> Unit = {},
    /** A manga is open over the tabs. */
    covered: Boolean = false,
) {
    var tab by tabState
    var focusSearch by focusSearchState
    var addBookOnStart by addBookOnStartState
    val context = LocalContext.current
    val shareTitle = stringResource(Res.string.action_share_diagnostics)
    val reviewDue = dueToday.size
    val libraryState by library.uiState.collectAsStateWithLifecycle()
    // Opaque, and on top: the tabs take all touches while ttu's list stays loaded below.
    BackHandler(enabled = tab != HomeTab.LIBRARY) { tab = HomeTab.LIBRARY }
    // Tapping the open tab again goes to the next page of the Library, Words and Progress;
    // Settings return to their main list below.
    var libraryTaps by remember { mutableIntStateOf(0) }
    var wordsTaps by remember { mutableIntStateOf(0) }
    var progressTaps by remember { mutableIntStateOf(0) }
    var settingsTaps by remember { mutableIntStateOf(0) }
    val onSelectTab = { selected: HomeTab ->
        if (selected == tab) {
            when (selected) {
                HomeTab.LIBRARY -> libraryTaps++
                HomeTab.WORDS -> wordsTaps++
                HomeTab.PROGRESS -> progressTaps++
                HomeTab.SETTINGS -> settingsTaps++
            }
        }
        tab = selected
        // A tab opens at its top level.
        overlays.dictionariesShown = false
        overlays.dictionariesFromBook = null
        overlays.ankiSettingsShown = false
    }
    val counts = mapOf(HomeTab.WORDS to reviewDue)
    val mangaShelf by container.mangaShelfSettings.named.collectAsStateWithLifecycle()
    val windowSize = LocalWindowInfo.current.containerSize
    // In landscape (wider than tall) the tabs go at the side and the screens get no bottom bar.
    val atTheSide = windowSize.width > windowSize.height
    Box(modifier = Modifier.fillMaxSize()) {
        val motionOn = LocalMotionEnabled.current
        val firstTab = remember { booleanArrayOf(true) }
        val bottomBar = @Composable {
            if (!atTheSide) HomeNavigationBar(selected = tab, onSelect = onSelectTab, manga = mangaShelf, counts = counts)
            // With the tabs at the side: what a screen pins above the bar stays clear of the system's.
            else Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
        }
        Row(modifier = Modifier.fillMaxSize()) {
            if (atTheSide) HomeNavigationRail(selected = tab, onSelect = onSelectTab, manga = mangaShelf, counts = counts)
            Box(
                modifier = Modifier
                    .weight(1f)
                    // Opaque, so the book's page behind never shows while a tab fades in.
                    .background(MaterialTheme.colorScheme.background)
                    // The rail keeps clear of the system bars on its side.
                    .then(if (atTheSide) Modifier.consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.Start)) else Modifier),
            ) {
                // The tab you switch to fades in over the background (150 ms, from 40 %); the first
                // tab shown, and E-ink mode, have no fade. A tab is tappable from its first frame.
                key(tab) {
                    val fade = remember { Animatable(if (motionOn && !firstTab[0]) TAB_FADE_START else 1f) }
                    val fadeSpec = motionTween<Float>(TAB_FADE_MS)
                    LaunchedEffect(Unit) {
                        firstTab[0] = false
                        fade.animateTo(1f, fadeSpec)
                    }
                    // The fade is a background-coloured veil over the tab's content, not an alpha on the
                    // tab: the bottom bar (inside the screen) stays solid. It stops above the bar.
                    var barHeight by remember { mutableIntStateOf(0) }
                    val tabBar = @Composable {
                        Box(Modifier.onSizeChanged { barHeight = it.height }) { bottomBar() }
                        DisposableEffect(Unit) { onDispose { barHeight = 0 } }
                    }
                    val onReadNext = { next: ReadNext ->
                        when (next) {
                            is ReadNext.Continue -> library.open(next.bookId)
                            ReadNext.Library -> tab = HomeTab.LIBRARY
                            ReadNext.Sample -> {
                                // Back from the book is the library, where it now is.
                                tab = HomeTab.LIBRARY
                                library.addSample()
                            }
                        }
                    }
                    val veil = MaterialTheme.colorScheme.background
                    Box(Modifier.fillMaxSize()) {
                when (tab) {
                    HomeTab.LIBRARY -> LibraryScreen(
                        bottomBar = tabBar,
                        onOpenDictionaries = {
                            tab = HomeTab.SETTINGS
                            overlays.dictionariesShown = true
                        },
                        viewModel = library,
                        addBookOnStart = addBookOnStart,
                        onAddBookStarted = { addBookOnStart = null },
                        onShowProgress = { tab = HomeTab.PROGRESS },
                        pageCycle = libraryTaps,
                        onOpenMangaSeries = onOpenMangaSeries,
                        onOpenMangaChapter = onOpenMangaChapter,
                        covered = covered || overlays.reviewShown || overlays.readerSettings,
                    )
                    HomeTab.WORDS -> WordsScreen(
                        bottomBar = tabBar,
                        onOpenLibrary = { tab = HomeTab.LIBRARY },
                        onOpenDictionaries = {
                            tab = HomeTab.SETTINGS
                            overlays.dictionariesShown = true
                        },
                        pageCycle = wordsTaps,
                        focusSearch = focusSearch,
                        onSearchFocused = { focusSearch = false },
                        reviewDue = reviewDue,
                        reviewNew = reviewNew.available,
                        reviewHeld = reviewNew.held,
                        reviewAgain = reviewNew.again,
                        reviewForgotten = remember(container) { container.reviewRepository.observeForgottenToday() }.collectAsStateWithLifecycle(0).value,
                        onLearnMore = { container.learnMoreToday { overlays.reviewShown = true } },
                        dueIds = dueToday.mapTo(HashSet()) { it.id },
                        onStartReview = { overlays.reviewShown = true },
                        readNext = libraryState.readNext(),
                        onReadNext = onReadNext,
                        reviewChoice = ReviewScopeChoice(reviewScope, reviewBooks.filter { !it.hidden }, container::scopeCounter) {
                            container.reviewScope.value = it
                        },
                        openable = openable,
                        // Back from the book returns to Words.
                        onOpenPlace = { place ->
                            when (place) {
                                is WordPlace.Book -> {
                                    overlays.openAt = place.position?.let { place.bookId to it }
                                    library.open(place.bookId)
                                }
                                is WordPlace.Manga -> onOpenManga(place.place)
                            }
                        },
                    )
                    HomeTab.PROGRESS -> ProgressTab(
                        bottomBar = tabBar,
                        onOpenBook = library::open,
                        pageCycle = progressTaps,
                        readNext = libraryState.readNext(),
                        onReadNext = onReadNext,
                        onOpenPlace = { bookId, position ->
                            overlays.openAt = bookId to position
                            library.open(bookId)
                        },
                        onReview = { overlays.reviewShown = true },
                    )
                    HomeTab.SETTINGS -> SettingsScreen(
                        bottomBar = tabBar,
                        resetToMain = settingsTaps,
                        onOpenProgress = { tab = HomeTab.PROGRESS },
                        showingDictionaries = overlays.dictionariesShown,
                        onShowDictionaries = { show ->
                            overlays.dictionariesShown = show
                            val from = overlays.dictionariesFromBook
                            overlays.dictionariesFromBook = null
                            if (!show && from != null) reviewBooks.firstOrNull { it.ttuId == from }?.let {
                                // Closing the book leads to the shelf, as when it was opened there.
                                tab = HomeTab.LIBRARY
                                library.open(it.id)
                            }
                        },
                        showingAnkiSettings = overlays.ankiSettingsShown,
                        onShowAnkiSettings = { overlays.ankiSettingsShown = it },
                        onOpenReaderSettings = {
                            overlays.openedFromMenu = false
                            overlays.readerSettings = true
                        },
                        onOpenSample = {
                            // Back from the book is the library, where it now is.
                            tab = HomeTab.LIBRARY
                            library.addSample(it)
                        },
                        onShareDiagnostics = {
                            val share = Intent(Intent.ACTION_SEND)
                                .setType("text/plain")
                                .putExtra(Intent.EXTRA_SUBJECT, "Honmani diagnostics")
                                .putExtra(Intent.EXTRA_TEXT, diagnostics.report(context))
                            context.startActivity(Intent.createChooser(share, shareTitle))
                        },
                    )
                }
                        // The fade is read while drawing only: the tab isn't composed again for each frame of it.
                        Box(
                            Modifier.fillMaxSize().drawBehind {
                                val alpha = 1f - fade.value
                                if (alpha > 0f) {
                                    drawRect(
                                        veil,
                                        size = Size(size.width, (size.height - barHeight).coerceAtLeast(0f)),
                                        alpha = alpha,
                                    )
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

private const val TAB_FADE_MS = 150
private const val TAB_FADE_START = 0.4f
