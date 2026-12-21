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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.honmani.reader.data.ai.AiSentenceContext
import app.honmani.reader.data.library.BookEntity
import app.honmani.reader.data.library.BookImporter
import app.honmani.reader.data.library.BookText
import app.honmani.reader.data.library.SearchHit
import app.honmani.reader.data.manga.MangaArchive
import app.honmani.reader.data.ocr.computeSha256
import app.honmani.reader.data.ocr.openPdfPageSource
import app.honmani.reader.data.words.LookupOrigin
import app.honmani.reader.sharedui.library.LibraryShelf
import app.honmani.reader.sharedui.library.PendingPdfOcr
import app.honmani.reader.sharedui.library.SharedLibraryScreen
import app.honmani.reader.sharedui.platform.HonmaniContainer
import app.honmani.reader.sharedui.platform.LayoutMode
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.LocalLayoutMode
import app.honmani.reader.sharedui.platform.LocalPlatformActions
import app.honmani.reader.sharedui.platform.MangaLookupRequest
import app.honmani.reader.sharedui.platform.PlatformActions
import app.honmani.reader.sharedui.platform.PlatformBackHandler
import app.honmani.reader.sharedui.platform.ReaderSlot
import app.honmani.reader.sharedui.progress.SharedProgressScreen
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
import app.honmani.reader.sharedui.theme.HonmaniTheme
import app.honmani.reader.sharedui.theme.MotionSpinner
import app.honmani.reader.sharedui.theme.ja
import app.honmani.reader.sharedui.words.SharedWordsScreen
import app.honmani.reader.ui.reader.BridgeMessage
import app.honmani.reader.ui.reader.TtuBook
import app.honmani.reader.ui.reader.TtuLibrary
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

private enum class AppTab {
    LIBRARY,
    WORDS,
    PROGRESS,
    SETTINGS,
}

private sealed interface MangaRoute {
    data class Series(val seriesId: String) : MangaRoute
    data class Viewer(val seriesId: String, val chapterKey: String) : MangaRoute
}

private data class TapBridgeContextPayload(
    val before: List<String> = emptyList(),
    val sentence: String = "",
    val after: List<String> = emptyList(),
)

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
    var activeLookup by remember { mutableStateOf<LookupRequest?>(null) }
    var pendingPdf by remember { mutableStateOf<PendingPdfOcr?>(null) }
    var libraryInitialShelf by rememberSaveable { mutableStateOf(LibraryShelf.BOOKS) }
    var evalJs by remember { mutableStateOf<(suspend (String) -> String?)?>(null) }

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
    }

    // Handle drag-and-drop files (desktop or platform drop targets).
    LaunchedEffect(droppedFiles) {
        droppedFiles.collect { files ->
            for (file in files) {
                if (!file.isFile) continue
                val ext = file.extension.lowercase()
                when (ext) {
                    "epub", "txt" -> {
                        val result = withContext(Dispatchers.IO) {
                            file.inputStream().use { stream ->
                                container.bookImporter.import(stream, file.name)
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
                        snackbarHostState.showSnackbar(msg)
                    }

                    "pdf" -> {
                        val outcome = withContext(Dispatchers.IO) {
                            val hash = computeSha256(file)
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
                                snackbarHostState.showSnackbar("“${duplicate.title}” is already in your library.")
                            }
                            pending != null -> {
                                selectedTab = AppTab.LIBRARY
                                openEpub = null
                                mangaRoute = null
                                pendingPdf = pending
                            }
                            else -> {
                                snackbarHostState.showSnackbar("Could not read PDF ${file.name}.")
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
                            libraryInitialShelf = LibraryShelf.MANGA
                            selectedTab = AppTab.LIBRARY
                            openEpub = null
                            snackbarHostState.showSnackbar("Added “${imported.title}” to Manga.")
                        } else {
                            snackbarHostState.showSnackbar("Could not import ${file.name}.")
                        }
                    }
                }
            }
        }
    }

    fun openBook(book: BookEntity) {
        openEpub = book
        activeLookup = null
        inBookSearchOpen = false
        readerSettingsOpen = false
        scope.launch {
            runCatching {
                val now = System.currentTimeMillis()
                withContext(Dispatchers.IO) { container.bookDao.setLastOpened(book.id, now) }
                val keepIds = withContext(Dispatchers.IO) { container.bookDao.ttuIdsExcept(book.id) }
                val ttuId = book.ttuId
                val ttuTitle = book.ttuTitle
                val known = if (ttuId != null && ttuTitle != null) {
                    TtuBook(ttuId, ttuTitle)
                } else {
                    null
                }
                val ensured = container.ttuLibrary.ensure(
                    known = known,
                    url = TtuLibrary.BOOK_FILES_PATH + book.fileName,
                    fileName = book.fileName,
                    keepIds = keepIds,
                )
                withContext(Dispatchers.IO) {
                    container.bookDao.setTtuBook(book.id, ensured.id, ensured.title)
                    container.bookDao.forgetTtuBookExcept(ensured.id, book.id)
                }
                openEpub = book.copy(ttuId = ensured.id, ttuTitle = ensured.title, lastOpenedAt = now)
                container.ttuLibrary.open(ensured.id)
            }.onFailure {
                snackbarHostState.showSnackbar("Could not open “${book.title}”.")
            }
        }
    }

    fun handleBridgeMessage(message: BridgeMessage) {
        when (message) {
            is BridgeMessage.Library -> container.ttuLibrary.onMessage(message.message)
            is BridgeMessage.Lookup -> {
                val tap = message.tap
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
            BridgeMessage.Escape -> {
                when {
                    activeLookup != null -> activeLookup = null
                    inBookSearchOpen -> inBookSearchOpen = false
                    readerSettingsOpen -> readerSettingsOpen = false
                    openEpub != null -> openEpub = null
                }
            }
            BridgeMessage.Search -> {
                if (openEpub != null) {
                    activeLookup = null
                    inBookSearchOpen = true
                }
            }
            BridgeMessage.OpenSettings -> {
                activeLookup = null
                readerSettingsOpen = true
            }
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
        val evaluator = evalJs
        val parsed = if (evaluator != null) {
            val raw = runCatching {
                evaluator("JSON.stringify(window.honmaniTapBridge ? window.honmaniTapBridge.getContext(3, 3) : null)")
            }.getOrNull()
            parseTapBridgeContext(raw)
        } else {
            null
        }
        return if (parsed != null && parsed.sentence.isNotBlank()) {
            AiSentenceContext(
                selectedSentence = parsed.sentence,
                beforeSentences = parsed.before,
                afterSentences = parsed.after,
                targetWord = fallback.text,
            )
        } else {
            AiSentenceContext(
                selectedSentence = fallback.sentence,
                beforeSentences = listOfNotNull(fallback.previousSentence.takeIf { it.isNotBlank() }),
                afterSentences = emptyList(),
                targetWord = fallback.text,
            )
        }
    }

    PlatformBackHandler(enabled = openEpub != null && readerVisible) {
        if (activeLookup != null) {
            activeLookup = null
        } else {
            openEpub = null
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
                            onClick = {
                                activeLookup = null
                                openEpub = null
                            },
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
                        )
                    }
                    val lookup = activeLookup
                    if (readerVisible && lookup != null) {
                        SharedLookupPanel(
                            request = lookup,
                            onClose = { activeLookup = null },
                            resolveAiContext = { resolveEpubAiContext(lookup) },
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
                    )
                    val lookup = activeLookup
                    if (readerVisible && lookup != null) {
                        Box(modifier = Modifier.align(Alignment.BottomCenter)) {
                            SharedLookupPanel(
                                request = lookup,
                                onClose = { activeLookup = null },
                                resolveAiContext = { resolveEpubAiContext(lookup) },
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
                                        initialShelf = libraryInitialShelf,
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
                                    AppTab.PROGRESS -> SharedProgressScreen()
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

private fun parseTapBridgeContext(raw: String?): TapBridgeContextPayload? {
    val trimmed = raw?.trim()?.takeIf { it.isNotEmpty() && it != "null" } ?: return null
    val unwrapped = if (trimmed.startsWith("\"") && trimmed.endsWith("\"")) {
        decodeJsonString(trimmed) ?: return null
    } else {
        trimmed
    }.trim()
    if (unwrapped.isEmpty() || unwrapped == "null" || !unwrapped.startsWith("{")) return null
    val sentence = extractJsonStringField(unwrapped, "sentence").orEmpty()
    val before = extractJsonStringArrayField(unwrapped, "before")
    val after = extractJsonStringArrayField(unwrapped, "after")
    return TapBridgeContextPayload(before = before, sentence = sentence, after = after)
}

private fun decodeJsonString(quoted: String): String? {
    if (quoted.length < 2 || quoted.first() != '"' || quoted.last() != '"') return null
    val sb = StringBuilder(quoted.length)
    var i = 1
    val end = quoted.length - 1
    while (i < end) {
        val c = quoted[i]
        if (c == '\\' && i + 1 < end) {
            i++
            when (val esc = quoted[i]) {
                '"' -> sb.append('"')
                '\\' -> sb.append('\\')
                '/' -> sb.append('/')
                'b' -> sb.append('\b')
                'f' -> sb.append('\u000C')
                'n' -> sb.append('\n')
                'r' -> sb.append('\r')
                't' -> sb.append('\t')
                'u' -> {
                    if (i + 4 < end) {
                        val code = quoted.substring(i + 1, i + 5).toIntOrNull(16) ?: return null
                        sb.append(code.toChar())
                        i += 4
                    } else {
                        return null
                    }
                }
                else -> sb.append(esc)
            }
        } else {
            sb.append(c)
        }
        i++
    }
    return sb.toString()
}

private fun extractJsonStringField(json: String, field: String): String? {
    val keyIdx = json.indexOf("\"$field\"")
    if (keyIdx < 0) return null
    val colon = json.indexOf(':', keyIdx + field.length + 2)
    if (colon < 0) return null
    var i = colon + 1
    while (i < json.length && json[i].isWhitespace()) i++
    if (i >= json.length || json[i] != '"') return null
    val end = findJsonStringEnd(json, i)
    if (end < 0) return null
    return decodeJsonString(json.substring(i, end + 1))
}

private fun extractJsonStringArrayField(json: String, field: String): List<String> {
    val keyIdx = json.indexOf("\"$field\"")
    if (keyIdx < 0) return emptyList()
    val colon = json.indexOf(':', keyIdx + field.length + 2)
    if (colon < 0) return emptyList()
    var i = colon + 1
    while (i < json.length && json[i].isWhitespace()) i++
    if (i >= json.length || json[i] != '[') return emptyList()
    i++
    val items = mutableListOf<String>()
    while (i < json.length) {
        while (i < json.length && (json[i].isWhitespace() || json[i] == ',')) i++
        if (i >= json.length || json[i] == ']') break
        if (json[i] != '"') break
        val end = findJsonStringEnd(json, i)
        if (end < 0) break
        decodeJsonString(json.substring(i, end + 1))?.let { items += it }
        i = end + 1
    }
    return items
}

private fun findJsonStringEnd(text: String, openQuote: Int): Int {
    var i = openQuote + 1
    while (i < text.length) {
        val c = text[i]
        if (c == '\\') {
            i += 2
            continue
        }
        if (c == '"') return i
        i++
    }
    return -1
}
