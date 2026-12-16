package app.honmani.reader.ui.words

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.LocalTextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.sp
import app.honmani.reader.data.library.BookEntity
import app.honmani.reader.ui.reader.LookupPanel
import app.honmani.reader.ui.reader.PanelUndo
import app.honmani.reader.ui.reader.ReaderViewModel
import app.honmani.reader.ui.review.ReadNext
import app.honmani.reader.ui.review.ReviewScopeChoice
import app.honmani.reader.ui.nextPageInCycle
import app.honmani.reader.ui.search.SearchViewModel
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.InputChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.honmani.reader.HonmaniApplication
import app.honmani.reader.R
import app.honmani.reader.ui.dismissOnTap
import app.honmani.reader.ui.keepTaps
import app.honmani.reader.data.words.WordEntity
import app.honmani.reader.data.words.WordLookupEntity
import app.honmani.reader.data.words.WordStatus
import app.honmani.reader.ui.ProgressBar
import app.honmani.reader.ui.anki.label
import app.honmani.reader.ui.anki.rememberAnkiAccess
import app.honmani.reader.ui.anki.rememberAnkiEnabled
import app.honmani.reader.ui.anki.KnownFromAnkiDialogs
import app.honmani.reader.ui.anki.rememberKnownFromAnki
import app.honmani.reader.ui.known.KnownWordsCard
import app.honmani.reader.ui.known.KnownWordsSheet
import app.honmani.reader.ui.anki.showAnkiCheck
import app.honmani.reader.ui.anki.showAnkiResult
import app.honmani.reader.ui.anki.showVoiceProblem
import app.honmani.reader.ui.theme.CollectHaptics
import app.honmani.reader.ui.theme.CollectSounds
import app.honmani.reader.ui.theme.HonmaniTheme
import app.honmani.reader.ui.theme.LocalMotionEnabled
import app.honmani.reader.ui.theme.MotionSpinner
import app.honmani.reader.ui.theme.ja
import app.honmani.reader.ui.theme.motionSpatial
import app.honmani.reader.ui.theme.rememberHaptics
import app.honmani.reader.ui.theme.motionSpring
import app.honmani.reader.ui.theme.motionScrollToPage
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** "Add all" asks first when it would make more cards than this. */
private const val ADD_ALL_WITHOUT_ASKING = 10

/** The words looked up while reading, most looked up (recently) first. */
@Composable
fun WordsScreen(
    bottomBar: @Composable () -> Unit,
    /** Counts taps on the Words tab while it is open: each one goes to the next page, the first after the last. */
    pageCycle: Int = 0,
    /** The launcher's "Search" shortcut asks for the search field; [onSearchFocused] once it has it. */
    focusSearch: Boolean = false,
    onSearchFocused: () -> Unit = {},
    /** The review's entrance under the search field: cards due, new words the session would start. */
    reviewDue: Int = 0,
    reviewNew: Int = 0,
    /** Ids of the words due today, marked with a dot in the list. */
    dueIds: Set<Long> = emptySet(),
    onStartReview: () -> Unit = {},
    /** The Review page's Stats button. */
    onShowStats: () -> Unit = {},
    /** What the Review page offers when there is nothing to review; null: nothing. */
    readNext: ReadNext? = null,
    onReadNext: (ReadNext) -> Unit = {},
    reviewChoice: ReviewScopeChoice = ReviewScopeChoice(),
    /** Opens Settings → Dictionaries, from the Dictionary page while none is installed. */
    onOpenDictionaries: () -> Unit = {},
    /** Ids of the books in the library: a word's sentence from one of them offers "Open in book". */
    libraryBookIds: Set<Long> = emptySet(),
    onOpenBook: (bookId: Long, position: Long?) -> Unit = { _, _ -> },
    /** Goes to the Library tab, from an empty word list. */
    onOpenLibrary: () -> Unit = {},
    viewModel: WordsViewModel = viewModel(factory = WordsViewModel.Factory),
    search: SearchViewModel = viewModel(factory = SearchViewModel.Factory),
    // Its own lookup panel, apart from the reader's: a search saves no word by itself.
    searchPanel: ReaderViewModel = viewModel(key = "search", factory = ReaderViewModel.SearchFactory),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    // Each change gets a snackbar with an undo; the next waits until it is gone. One still showing when
    // the tab was left comes back with it.
    var change by remember { mutableStateOf(viewModel.shownChange) }
    LaunchedEffect(viewModel) {
        snapshotFlow { change }.first { current -> current == null }
        viewModel.changes.collect {
            change = it
            viewModel.shownChange = it
            snapshotFlow { change }.first { current -> current == null }
        }
    }
    val current = change
    val message = current?.let {
        when (it) {
            is WordChange.Learned -> stringResource(R.string.word_moved_to_learned, it.expression)
            is WordChange.Deleted -> stringResource(R.string.word_deleted, it.expression)
            is WordChange.Ignored -> stringResource(R.string.word_ignored, it.expression)
            is WordChange.LearnedMany -> pluralStringResource(R.plurals.words_moved_to_learned_many, it.ids.size, it.ids.size)
            is WordChange.LearningMany -> pluralStringResource(R.plurals.words_moved_to_learning_many, it.ids.size, it.ids.size)
            is WordChange.IgnoredMany -> pluralStringResource(R.plurals.words_ignored_many, it.ids.size, it.ids.size)
            is WordChange.DeletedMany -> pluralStringResource(R.plurals.words_deleted_many, it.deleted.size, it.deleted.size)
        }
    }
    val undoLabel = stringResource(R.string.action_undo)
    val context = LocalContext.current
    val resources = LocalResources.current
    val anki = rememberAnkiAccess()
    val ankiEnabled = rememberAnkiEnabled()
    val exportFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) viewModel.exportToFile(uri.toString())
    }
    val exportPackage = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        if (uri != null) viewModel.exportPackage(uri.toString())
    }
    val exportCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) viewModel.exportCsv(uri.toString())
    }
    LaunchedEffect(viewModel) {
        viewModel.ankiOutcomes.collect { outcome ->
            when (outcome) {
                is AnkiOutcome.One -> showAnkiResult(context, outcome.expression, outcome.result)
                is AnkiOutcome.Many -> showAnkiMany(context, outcome)
                is AnkiOutcome.Exported -> Toast.makeText(context, exportedMessage(resources, outcome), Toast.LENGTH_LONG).show()
                is AnkiOutcome.CsvExported -> Toast.makeText(
                    context,
                    resources.getQuantityString(R.plurals.csv_words_exported, outcome.count, outcome.count),
                    Toast.LENGTH_LONG,
                ).show()
                is AnkiOutcome.Checked -> showAnkiCheck(context, outcome.result)
                AnkiOutcome.ExportFailed ->
                    Toast.makeText(context, R.string.anki_export_failed, Toast.LENGTH_LONG).show()
            }
        }
    }
    val knownFromAnki = rememberKnownFromAnki("words")
    KnownFromAnkiDialogs(knownFromAnki)
    val ankiSettings = remember { (context.applicationContext as HonmaniApplication).container.ankiSettings }
    val offered by ankiSettings.knownFromAnkiOffered.collectAsStateWithLifecycle()
    // Only for readers who have AnkiDroid at all.
    val offerKnown = !offered && remember { (context.applicationContext as HonmaniApplication).container.ankiDroid.packageName() != null }
    var confirmAddAll by rememberSaveable { mutableStateOf(false) }
    if (confirmAddAll) {
        AlertDialog(
            onDismissRequest = { confirmAddAll = false },
            title = { Text(pluralStringResource(R.plurals.anki_add_all_title, uiState.notInAnki, uiState.notInAnki)) },
            text = { Text(stringResource(R.string.anki_add_all_text)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmAddAll = false
                    anki.whenReady(viewModel::addAllToAnki)
                }) { Text(stringResource(R.string.action_add)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmAddAll = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
    LaunchedEffect(current) {
        if (current != null && message != null) {
            val result = snackbarHostState.showSnackbar(message, undoLabel, duration = SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) viewModel.undo(current)
            viewModel.shownChange = null
            change = null
        }
    }

    var showSession by rememberSaveable { mutableStateOf(false) }
    if (showSession) SessionSheet(uiState.session, onDismiss = { showSession = false })
    var showIgnored by rememberSaveable { mutableStateOf(false) }
    if (showIgnored) {
        val ignored by viewModel.ignoredWords.collectAsStateWithLifecycle()
        IgnoredSheet(ignored, onUnignore = viewModel::unignore, onDismiss = { showIgnored = false })
    }

    // The dictionary search: results while typing, the last searches when the field is empty.
    val searchQuery by search.query.collectAsStateWithLifecycle()
    val searchResults by search.results.collectAsStateWithLifecycle()
    val history by search.history.collectAsStateWithLifecycle()
    val panel by searchPanel.panel.collectAsStateWithLifecycle()
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val pager = rememberPagerState(initialPage = WordsPage.REVIEW.ordinal) { WordsPage.entries.size }
    val scope = rememberCoroutineScope()
    // The field takes focus once the Dictionary page is there: a tap on its tab or the launcher's shortcut.
    var focusWanted by remember { mutableStateOf(false) }
    LaunchedEffect(focusSearch) {
        if (focusSearch) {
            pager.scrollToPage(WordsPage.DICTIONARY.ordinal)
            focusWanted = true
            onSearchFocused()
        }
    }
    LaunchedEffect(focusWanted) {
        if (focusWanted) {
            snapshotFlow { pager.currentPage == WordsPage.DICTIONARY.ordinal && !pager.isScrollInProgress }.first { it }
            focus.requestFocus()
            keyboard?.show()
            focusWanted = false
        }
    }
    // Leaving the Dictionary page closes the keyboard.
    LaunchedEffect(pager) {
        snapshotFlow { pager.currentPage }.collect {
            if (it != WordsPage.DICTIONARY.ordinal) {
                focusManager.clearFocus()
                keyboard?.hide()
            }
        }
    }
    // A tap on the Words tab while it is open: on to the next page.
    val motion = LocalMotionEnabled.current
    val firstPageCycle = remember { pageCycle }
    LaunchedEffect(pageCycle) {
        if (pageCycle != firstPageCycle) pager.motionScrollToPage(nextPageInCycle(pager.currentPage, WordsPage.entries.size), motion)
    }
    LaunchedEffect(searchPanel) {
        searchPanel.ankiResults.collect { (expression, result) -> showAnkiResult(context, expression, result) }
    }
    CollectHaptics(searchPanel.haptics)
    CollectSounds(searchPanel.sounds)
    CollectSounds(viewModel.sounds)
    LaunchedEffect(searchPanel) {
        searchPanel.voiceProblems.collect { showVoiceProblem(context, it) }
    }
    // The search panel's changes get their own host, above the panel (the Scaffold's is under it).
    val panelSnackbar = remember { SnackbarHostState() }
    PanelUndo(searchPanel, panelSnackbar)
    // Back from Words or Dictionary goes to Review, the page the tab opens on, as Progress's sections go to the first.
    BackHandler(enabled = panel == null && pager.currentPage != WordsPage.REVIEW.ordinal) {
        scope.launch { pager.motionScrollToPage(WordsPage.REVIEW.ordinal, motion) }
    }
    val searchWords = remember(searchQuery, uiState.learning, uiState.known) {
        searchWords(uiState.learning.orEmpty() + uiState.known.orEmpty(), searchQuery).take(MAX_WORDS_IN_SEARCH)
    }
    fun open(show: () -> Unit) {
        search.remember()
        keyboard?.hide()
        focusManager.clearFocus()
        show()
    }
    var showHelp by rememberSaveable { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize()) {
    Scaffold(
        // No title (the bottom bar names the tab): Review, Words and Dictionary, as tabs to tap or
        // swipe between like Progress's sections.
        topBar = {
            Surface(color = TabRowDefaults.primaryContainerColor) {
                PrimaryTabRow(
                    selectedTabIndex = pager.currentPage,
                    modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars),
                ) {
                    WordsPage.entries.forEachIndexed { index, page ->
                        Tab(
                            selected = index == pager.currentPage,
                            onClick = {
                                if (page == WordsPage.DICTIONARY) focusWanted = true
                                scope.launch { pager.motionScrollToPage(index, motion) }
                            },
                            text = {
                                Text(
                                    if (page == WordsPage.REVIEW && reviewDue > 0) {
                                        stringResource(R.string.words_tab_review_due, reviewDue)
                                    } else {
                                        stringResource(page.label)
                                    },
                                    maxLines = 1,
                                    autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = LocalTextStyle.current.fontSize),
                                )
                            },
                        )
                    }
                }
            }
        },
        bottomBar = bottomBar,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        HorizontalPager(
            state = pager,
            flingBehavior = PagerDefaults.flingBehavior(pager, snapAnimationSpec = motionSpatial()),
            modifier = Modifier.padding(padding).fillMaxSize(),
        ) { index ->
            when (WordsPage.entries[index]) {
                WordsPage.WORDS -> WordsContent(
                    uiState = uiState,
                    now = remember(uiState.learning, uiState.known) { System.currentTimeMillis() },
                    padding = padding,
                    onFilter = viewModel::setFilter,
                    onQuery = viewModel::setQuery,
                    onBook = viewModel::setBook,
                    books = remember(reviewChoice.books, uiState.lookedUpBooks) {
                        reviewChoice.books.filter { it.id in uiState.lookedUpBooks }
                    },
                    onToggleExpanded = viewModel::toggleExpanded,
                    onToggleReadWord = viewModel::toggleReadWord,
                    onSetStarred = viewModel::setStarred,
                    onMarkLearned = viewModel::markLearned,
                    onMarkLearning = viewModel::markLearning,
                    onDelete = viewModel::delete,
                    onIgnore = viewModel::ignore,
                    onSort = viewModel::setSort,
                    onToggleSelected = viewModel::toggleSelected,
                    onSelectAll = viewModel::selectAll,
                    onClearSelection = viewModel::clearSelection,
                    onMarkLearnedMany = viewModel::markLearnedMany,
                    onMarkLearningMany = viewModel::markLearningMany,
                    onIgnoreMany = viewModel::ignoreMany,
                    onDeleteMany = viewModel::deleteMany,
                    onShowIgnored = { showIgnored = true },
                    onAddToAnki = { word, lookup -> anki.whenReady { viewModel.addToAnki(word, lookup) } },
                    onAddAllToAnki = {
                        if (uiState.notInAnki > ADD_ALL_WITHOUT_ASKING) confirmAddAll = true else anki.whenReady(viewModel::addAllToAnki)
                    },
                    onExport = { exportFile.launch(resources.getString(R.string.anki_export_file_name)) },
                    onExportPackage = { exportPackage.launch(resources.getString(R.string.anki_package_file_name)) },
                    onExportCsv = { exportCsv.launch(resources.getString(R.string.csv_words_file_name)) },
                    onShowSession = { showSession = true },
                    onShowHelp = { showHelp = true },
                    onCheckAnki = { anki.whenReady(viewModel::checkAgainstAnki) },
                    offerKnown = offerKnown && ankiEnabled,
                    ankiEnabled = ankiEnabled,
                    onOfferKnown = knownFromAnki::start,
                    onDismissOffer = { ankiSettings.setKnownFromAnkiOffered(true) },
                    dueIds = dueIds,
                    libraryBookIds = libraryBookIds,
                    onOpenBook = onOpenBook,
                    onOpenDictionaries = onOpenDictionaries,
                    onOpenLibrary = onOpenLibrary,
                )
                WordsPage.REVIEW -> ReviewPage(
                    due = reviewDue,
                    newWords = reviewNew,
                    starredLearning = uiState.learning.orEmpty().count { it.starred },
                    onStart = onStartReview,
                    choice = reviewChoice,
                    // Unknown until both lists are loaded: no flash of the empty page.
                    hasWords = uiState.learning?.isEmpty() != true || uiState.known?.isEmpty() != true,
                    onShowStats = onShowStats,
                    readNext = readNext,
                    onReadNext = onReadNext,
                )
                WordsPage.DICTIONARY -> DictionaryPage(
                    padding = padding,
                    query = searchQuery,
                    results = searchResults,
                    words = searchWords,
                    history = history,
                    focusRequester = focus,
                    onQuery = search::setQuery,
                    onSearch = {
                        search.remember()
                        keyboard?.hide()
                    },
                    onOpenGroup = { open { searchPanel.showSearched(it) } },
                    onOpenWord = { open { searchPanel.showSearched(it.expression, it.reading) } },
                    onHistory = search::setQuery,
                    onForget = search::forget,
                    onForgetAll = {
                        search.forgetAll()
                        scope.launch {
                            val result = snackbarHostState.showSnackbar(
                                resources.getString(R.string.search_history_cleared), undoLabel, duration = SnackbarDuration.Long,
                            )
                            if (result == SnackbarResult.ActionPerformed) search.undoForgetAll()
                        }
                    },
                    onRetry = search::retry,
                    onOpenDictionaries = onOpenDictionaries,
                )
            }
        }
    }
    if (showHelp) HowItWorksScreen(onBack = { showHelp = false })
    val state = panel
    if (state != null) {
        BackHandler { if (!searchPanel.back()) searchPanel.dismiss() }
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = SCRIM_ALPHA))
                // A tap beside the panel closes it, as one beside a dialog does.
                .dismissOnTap(searchPanel::dismiss),
        ) {
            LookupPanel(
                state = state,
                availableHeight = maxHeight,
                onClose = searchPanel::dismiss,
                onOpenDictionaries = {
                    searchPanel.dismiss()
                    onOpenDictionaries()
                },
                onAddToAnki = { group -> anki.whenReady { searchPanel.addToAnki(group) } },
                showAnki = ankiEnabled,
                onSetStarred = searchPanel::setStarred,
                onSetIgnored = searchPanel::setIgnored,
                onMarkLearned = searchPanel::markLearned,
                onSetFurigana = searchPanel::setFurigana,
                onListen = searchPanel::listen,
                onLookupWord = searchPanel::lookupWord,
                onShowKanji = searchPanel::showKanji,
                onBack = { searchPanel.back() },
                onLearn = searchPanel::learn,
                onRemove = searchPanel::removeWord,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .keepTaps(),
            )
        }
    }
    SnackbarHost(panelSnackbar, modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
    }
}

/** The pages of Words, in tab order. */
private enum class WordsPage(val label: Int) {
    REVIEW(R.string.review_title),
    WORDS(R.string.nav_words),
    DICTIONARY(R.string.words_tab_dictionary),
}

/** Saved words a search lists under the dictionaries' at most. */
private const val MAX_WORDS_IN_SEARCH = 50

private const val SCRIM_ALPHA = 0.32f

@Composable
private fun WordsContent(
    uiState: WordsUiState,
    now: Long,
    padding: PaddingValues,
    onFilter: (WordFilter) -> Unit,
    onToggleExpanded: (id: Long) -> Unit,
    onToggleReadWord: (expression: String) -> Unit,
    onSetStarred: (id: Long, starred: Boolean) -> Unit,
    onMarkLearned: (WordEntity) -> Unit,
    onMarkLearning: (id: Long) -> Unit,
    onDelete: (id: Long) -> Unit,
    onIgnore: (WordEntity) -> Unit = {},
    onSort: (WordFilter, WordSort) -> Unit = { _, _ -> },
    onToggleSelected: (id: Long) -> Unit = {},
    onSelectAll: (ids: Collection<Long>) -> Unit = {},
    onClearSelection: () -> Unit = {},
    onMarkLearnedMany: (ids: Collection<Long>) -> Unit = {},
    onMarkLearningMany: (ids: Collection<Long>) -> Unit = {},
    onIgnoreMany: (ids: Collection<Long>) -> Unit = {},
    onDeleteMany: (ids: Collection<Long>) -> Unit = {},
    onAddToAnki: (WordEntity, WordLookupEntity?) -> Unit,
    onAddAllToAnki: () -> Unit,
    onExport: () -> Unit,
    onExportPackage: () -> Unit,
    onShowIgnored: () -> Unit = {},
    onQuery: (String) -> Unit = {},
    /** The library books with a lookup, offered by the book filter. */
    books: List<BookEntity> = emptyList(),
    onBook: (WordsBook?) -> Unit = {},
    onExportCsv: () -> Unit = {},
    onShowSession: () -> Unit = {},
    onShowHelp: () -> Unit = {},
    onCheckAnki: () -> Unit = {},
    offerKnown: Boolean = false,
    ankiEnabled: Boolean = true,
    onOfferKnown: () -> Unit = {},
    onDismissOffer: () -> Unit = {},
    dueIds: Set<Long> = emptySet(),
    libraryBookIds: Set<Long> = emptySet(),
    onOpenBook: (bookId: Long, position: Long?) -> Unit = { _, _ -> },
    onOpenDictionaries: (() -> Unit)? = null,
    onOpenLibrary: () -> Unit = {},
) {
    // Above the keyboard when the filter field is typed in.
    Column(modifier = Modifier.fillMaxSize().consumeWindowInsets(padding).imePadding()) {
        var searchOpen by rememberSaveable { mutableStateOf(uiState.query.isNotEmpty()) }
        var requestFilterFocus by remember { mutableStateOf(false) }
        val closeSearch = {
            searchOpen = false
            requestFilterFocus = false
            onQuery("")
        }
        BackHandler(enabled = searchOpen, onBack = closeSearch)
        var pickBook by rememberSaveable { mutableStateOf(false) }
        val filter = uiState.filter
        val sort = uiState.sortOf(filter)
        // The list as shown: searched, narrowed to a book and in the chosen order.
        val shownWords = remember(filter, uiState.learning, uiState.known, uiState.query, uiState.bookWords, sort) {
            (if (filter == WordFilter.LEARNING) uiState.learning else uiState.known)
                ?.let { sortWords(filterByBook(filterWords(it, uiState.query), uiState.bookWords), sort) }
        }
        val listStates = WordFilter.entries.map { rememberLazyListState() }
        val activeListState = if (uiState.query.isNotEmpty() || uiState.book != null) {
            remember(filter, uiState.query, uiState.book?.id) { LazyListState() }
        } else {
            listStates[filter.ordinal]
        }
        val scope = rememberCoroutineScope()
        // Words picked for a bulk action; only those on screen count.
        val selectedWords = remember(shownWords, uiState.selected) { shownWords.orEmpty().filter { it.id in uiState.selected } }
        val selecting = selectedWords.isNotEmpty()
        // Declared after the search's, so Back ends the picking first.
        BackHandler(enabled = selecting, onBack = onClearSelection)
        var confirmDelete by rememberSaveable { mutableStateOf(false) }
        if (confirmDelete && selecting) {
            val ids = selectedWords.map { it.id }
            AlertDialog(
                onDismissRequest = { confirmDelete = false },
                title = { Text(pluralStringResource(R.plurals.words_delete_many_title, ids.size, ids.size)) },
                text = { Text(stringResource(R.string.words_delete_many_text)) },
                confirmButton = {
                    TextButton(onClick = {
                        confirmDelete = false
                        onDeleteMany(ids)
                    }) { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) }
                },
                dismissButton = {
                    TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.action_cancel)) }
                },
            )
        }
        // One quiet row: Learning and Known as chips, a magnifier for the filter, the menu.
        if (selecting) {
            WordsSelectionBar(
                count = selectedWords.size,
                filter = filter,
                canMoveBack = selectedWords.any { it.status == WordStatus.LEARNED },
                onClear = onClearSelection,
                onSelectAll = { onSelectAll(shownWords.orEmpty().map { it.id }) },
                onMarkLearned = { onMarkLearnedMany(selectedWords.map { it.id }) },
                // Words known from review or reading alone have no mark to take back.
                onMarkLearning = { onMarkLearningMany(selectedWords.filter { it.status == WordStatus.LEARNED }.map { it.id }) },
                onIgnore = { onIgnoreMany(selectedWords.map { it.id }) },
                onDelete = { if (selectedWords.size > 1) confirmDelete = true else onDeleteMany(selectedWords.map { it.id }) },
            )
        } else Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp),
        ) {
            if (searchOpen) {
                val focus = remember { FocusRequester() }
                val keyboard = LocalSoftwareKeyboardController.current
                val focusManager = LocalFocusManager.current
                LaunchedEffect(requestFilterFocus) {
                    if (requestFilterFocus) {
                        requestFilterFocus = false
                        focus.requestFocus()
                    }
                }
                OutlinedTextField(
                    value = uiState.query,
                    onValueChange = onQuery,
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.words_search_hint), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    trailingIcon = {
                        IconButton(onClick = closeSearch) {
                            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.words_search_close))
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        keyboard?.hide()
                        focusManager.clearFocus()
                    }),
                    modifier = Modifier.weight(1f).padding(vertical = 4.dp).focusRequester(focus),
                )
            } else {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                ) {
                    WordFilter.entries.forEach { filter ->
                        val selected = uiState.filter == filter
                        FilterChip(
                            selected = selected,
                            onClick = { onFilter(filter) },
                            label = {
                                Text(
                                    stringResource(
                                        filterLabel(filter),
                                        if (filter == WordFilter.LEARNING) uiState.learning?.size ?: 0 else uiState.knownCount,
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            leadingIcon = if (selected) {
                                { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                            } else {
                                null
                            },
                            colors = selectedChipColors(),
                        )
                    }
                }
                IconButton(onClick = {
                    searchOpen = true
                    requestFilterFocus = true
                }) {
                    Icon(Icons.Filled.Search, contentDescription = stringResource(R.string.words_search_open))
                }
            }
            val shown = if (uiState.filter == WordFilter.LEARNING) uiState.learning else uiState.known
            var sortOpen by remember { mutableStateOf(false) }
            WordSortMenu(filter = filter, current = sort, expanded = sortOpen, onDismiss = { sortOpen = false }, onSelect = {
                onSort(filter, it)
                // The new order starts at the top.
                scope.launch { activeListState.scrollToItem(0) }
            })
            WordsMenu(
                onSort = { sortOpen = true },
                onShowHelp = onShowHelp,
                onShowSession = onShowSession,
                onShowIgnored = onShowIgnored,
                onPickBook = if (books.isNotEmpty()) ({ pickBook = true }) else null,
                onExport = onExport,
                onExportPackage = onExportPackage,
                onExportCsv = onExportCsv,
                ankiEnabled = ankiEnabled,
                onOpenDictionaries = onOpenDictionaries,
                exportEnabled = !shown.isNullOrEmpty() && uiState.ankiProgress == null,
            )
        }
        // The book the lists are narrowed to: a tap picks another, the cross shows all books.
        val book = uiState.book
        if (book != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 16.dp, end = 4.dp),
            ) {
                InputChip(
                    selected = true,
                    onClick = { pickBook = true },
                    label = { Text(book.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.weight(1f, fill = false),
                )
                IconButton(onClick = { onBook(null) }) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = stringResource(R.string.words_all_books_description),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
        if (pickBook) {
            BookPickerDialog(
                books = books,
                title = stringResource(R.string.words_pick_book),
                allLabel = stringResource(R.string.words_all_books),
                onPick = { picked ->
                    pickBook = false
                    onBook(picked?.let { WordsBook(it.id, it.title) })
                },
                onDismiss = { pickBook = false },
            )
        }
        val progress = uiState.ankiProgress
        if (progress != null) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(
                    text = stringResource(
                        if (uiState.savingPackage) R.string.anki_package_progress else R.string.anki_adding_progress,
                        progress.first + 1,
                        progress.second,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
                ProgressBar(
                    progress = { progress.first.toFloat() / progress.second.coerceAtLeast(1) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                )
            }
        }
        WordList(
            filter = filter,
            listState = activeListState,
            words = shownWords,
            selecting = selecting,
            selected = uiState.selected,
            onToggleSelected = onToggleSelected,
            // Known from reading alone: never looked up, so in no book.
            knownByReading = if (filter == WordFilter.KNOWN && uiState.book == null) filterReadWords(uiState.knownByReading, uiState.query) else emptyList(),
            uiState = uiState,
            now = now,
            dueIds = dueIds,
            onToggleExpanded = onToggleExpanded,
            onToggleReadWord = onToggleReadWord,
            onSetStarred = onSetStarred,
            onMarkLearned = onMarkLearned,
            onMarkLearning = onMarkLearning,
            onDelete = onDelete,
            onIgnore = onIgnore,
            onAddToAnki = onAddToAnki,
            onAddAllToAnki = onAddAllToAnki,
            onCheckAnki = onCheckAnki,
            offerKnown = offerKnown,
            ankiEnabled = ankiEnabled,
            onOfferKnown = onOfferKnown,
            onDismissOffer = onDismissOffer,
            libraryBookIds = libraryBookIds,
            onOpenBook = onOpenBook,
            onOpenDictionaries = onOpenDictionaries,
            onOpenLibrary = onOpenLibrary,
        )
    }
}

/**
 * Filter chips whose selected one is filled with the theme's primary colour: the default pale
 * container is hard to tell from an unselected chip, in light themes especially.
 */
@Composable
internal fun selectedChipColors() = FilterChipDefaults.filterChipColors(
    selectedContainerColor = MaterialTheme.colorScheme.primary,
    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
    selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary,
)

/** One of the two lists: [words] saved, then (known list) [knownByReading]. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WordList(
    filter: WordFilter,
    listState: LazyListState,
    words: List<WordEntity>?,
    selecting: Boolean,
    selected: Set<Long>,
    onToggleSelected: (id: Long) -> Unit,
    knownByReading: List<Pair<String, Int>>,
    uiState: WordsUiState,
    now: Long,
    dueIds: Set<Long>,
    onToggleExpanded: (id: Long) -> Unit,
    onToggleReadWord: (expression: String) -> Unit,
    onSetStarred: (id: Long, starred: Boolean) -> Unit,
    onMarkLearned: (WordEntity) -> Unit,
    onMarkLearning: (id: Long) -> Unit,
    onDelete: (id: Long) -> Unit,
    onIgnore: (WordEntity) -> Unit = {},
    onAddToAnki: (WordEntity, WordLookupEntity?) -> Unit,
    onAddAllToAnki: () -> Unit,
    onCheckAnki: () -> Unit = {},
    offerKnown: Boolean = false,
    ankiEnabled: Boolean = true,
    onOfferKnown: () -> Unit = {},
    onDismissOffer: () -> Unit = {},
    libraryBookIds: Set<Long> = emptySet(),
    onOpenBook: (bookId: Long, position: Long?) -> Unit = { _, _ -> },
    onOpenDictionaries: (() -> Unit)? = null,
    onOpenLibrary: () -> Unit = {},
) {
    // The empty Known list offers the way to fill it without reading: tell Honmani what is known already.
    var showKnown by rememberSaveable { mutableStateOf(false) }
    if (showKnown) KnownWordsSheet(onDismiss = { showKnown = false }, onOpenDictionaries = onOpenDictionaries)
    when {
        words == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            MotionSpinner()
        }
        words.isEmpty() && knownByReading.isEmpty() && uiState.query.isNotBlank() -> Text(
            text = stringResource(R.string.words_search_empty, uiState.query.trim()),
            style = MaterialTheme.typography.bodyMedium.ja(),
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
        )
        else -> LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 8.dp), modifier = Modifier.fillMaxSize()) {
            val isEmpty = words.isEmpty() && knownByReading.isEmpty()
            if (!isEmpty && filter == WordFilter.LEARNING && ankiEnabled) {
                item(key = "ankiActions") {
                    // Wraps below the first button on a narrow screen or with large text.
                    FlowRow(
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    ) {
                        if (uiState.ankiProgress == null && uiState.notInAnki > 0) {
                            // No icon: with it the two buttons don't fit on one row of a phone.
                            FilledTonalButton(onClick = onAddAllToAnki) {
                                Text(stringResource(R.string.action_add_all_to_anki, uiState.notInAnki))
                            }
                        }
                        TextButton(
                            onClick = onCheckAnki,
                            enabled = !uiState.checkingAnki && uiState.ankiProgress == null,
                        ) { Text(stringResource(R.string.action_check_against_anki)) }
                    }
                }
            }
            if (filter == WordFilter.LEARNING && uiState.query.isBlank() && uiState.book == null && offerKnown) {
                item(key = "offerKnown") {
                    // Fades out when closed; still in E-ink mode. Settings > Anki and Words ⋮ keep the action.
                    Row(
                        modifier = (
                            if (LocalMotionEnabled.current) {
                                Modifier.animateItem(fadeInSpec = motionSpring(), placementSpec = motionSpring(), fadeOutSpec = motionSpring())
                            } else {
                                Modifier
                            }
                            )
                            .padding(start = 16.dp, top = 8.dp, bottom = 8.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.anki_known_offer), style = MaterialTheme.typography.bodyMedium)
                            TextButton(onClick = onOfferKnown) { Text(stringResource(R.string.anki_known_choose)) }
                        }
                        IconButton(onClick = onDismissOffer) {
                            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.words_card_hide))
                        }
                    }
                }
            }
            if (filter == WordFilter.LEARNING && uiState.query.isBlank() && uiState.book == null) {
                item(key = "knownCard") { KnownWordsCard(onOpenDictionaries) }
            }
            if (isEmpty) {
                // A way forward, as on the empty Statistics page: words come from reading.
                item(key = "empty") {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                    ) {
                        Text(
                            text = if (uiState.book != null) {
                                stringResource(R.string.words_book_empty, uiState.book.title)
                            } else {
                                stringResource(emptyText(filter))
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                        )
                        val offerKnownSheet = filter == WordFilter.KNOWN && uiState.book == null
                        if (offerKnownSheet) {
                            Button(onClick = { showKnown = true }) { Text(stringResource(R.string.known_title)) }
                            TextButton(onClick = onOpenLibrary) { Text(stringResource(R.string.stats_open_library)) }
                        } else {
                            Button(onClick = onOpenLibrary) { Text(stringResource(R.string.stats_open_library)) }
                        }
                    }
                }
            }
            items(words, key = { it.id }) { word ->
                val expanded = word.id == uiState.expanded
                // Removals and reorders glide; still in E-ink mode.
                Column(if (LocalMotionEnabled.current) Modifier.animateItem() else Modifier) {
                    val allLookups = if (expanded) uiState.lookups.filter { it.wordId == word.id } else emptyList()
                    val place = OpenInBook.placeOf(allLookups, libraryBookIds)
                    val lookups = distinctSentences(allLookups)
                    WordRow(
                        word = word,
                        now = now,
                        savedDate = uiState.sortOf(filter).let { it == WordSort.NEWEST || it == WordSort.OLDEST },
                        steps = if (filter == WordFilter.LEARNING) uiState.steps[word.id] else null,
                        memory = if (filter == WordFilter.LEARNING) uiState.memory[word.id] else null,
                        frequency = uiState.frequencies[word.id],
                        due = word.id in dueIds,
                        expanded = expanded,
                        lookups = lookups,
                        onOpenBook = place?.let { { onOpenBook(it.bookId, it.position) } },
                        onToggleExpanded = { if (selecting) onToggleSelected(word.id) else onToggleExpanded(word.id) },
                        selecting = selecting,
                        selected = word.id in selected,
                        onLongPress = { onToggleSelected(word.id) },
                        onSetStarred = { onSetStarred(word.id, it) },
                        onMarkLearned = { onMarkLearned(word) },
                        onMarkLearning = { onMarkLearning(word.id) },
                        onDelete = { onDelete(word.id) },
                        onIgnore = { onIgnore(word) },
                        onAddToAnki = { lookup -> onAddToAnki(word, lookup) },
                        ankiEnabled = ankiEnabled,
                        adding = word.id in uiState.addingToAnki,
                    )
                    HorizontalDivider()
                }
            }
            items(knownByReading, key = { "read:" + it.first }) { (expression, reads) ->
                ReadWordRow(
                    expression = expression,
                    reads = reads,
                    details = uiState.readWord?.takeIf { it.expression == expression },
                    onToggle = { onToggleReadWord(expression) },
                )
                HorizontalDivider()
            }
        }
    }
}

private fun filterLabel(filter: WordFilter) = when (filter) {
    WordFilter.LEARNING -> R.string.words_filter_learning
    WordFilter.KNOWN -> R.string.words_filter_known
}

private fun emptyText(filter: WordFilter) = when (filter) {
    WordFilter.LEARNING -> R.string.words_empty_learning
    WordFilter.KNOWN -> R.string.words_empty_known
}

@Preview
@Composable
private fun WordsPreview() {
    val now = 1_800_000_000_000L
    fun word(id: Long, expression: String, reading: String, gloss: String, count: Int, starred: Boolean = false) =
        WordEntity(
            id = id,
            expression = expression,
            reading = reading,
            gloss = gloss,
            starred = starred,
            lookupCount = count,
            firstLookedUpAt = now - 86_400_000L * 3,
            lastLookedUpAt = now - 3_600_000L,
            rankKey = 0.0,
            lastSentence = "吾輩は猫である。名前はまだ無い。",
            lastSurfaceStart = 8,
            lastSurfaceEnd = 10,
            lastBookTitle = "吾輩は猫である",
        )
    HonmaniTheme {
        WordsContent(
            uiState = WordsUiState(
                learning = listOf(
                    word(1, "名前", "なまえ", "name; full name", 4, starred = true),
                    word(2, "見当", "けんとう", "estimate; guess; aim", 2),
                ),
                known = emptyList(),
                steps = mapOf(1L to 4, 2L to 1),
                knownCount = 40,
                notInAnki = 2,
            ),
            now = now,
            padding = PaddingValues(),
            onFilter = {},
            onToggleExpanded = {},
            onToggleReadWord = {},
            onSetStarred = { _, _ -> },
            onMarkLearned = {},
            onMarkLearning = {},
            onDelete = {},
            onAddToAnki = { _, _ -> },
            onAddAllToAnki = {},
            onExport = {},
            onExportPackage = {},
        )
    }
}

/** What an export saved, with why cards have no audio, if so. */
private fun exportedMessage(resources: android.content.res.Resources, outcome: AnkiOutcome.Exported): String {
    val saved = resources.getQuantityString(
        if (outcome.packaged) R.plurals.anki_exported_package else R.plurals.anki_exported,
        outcome.count,
        outcome.count,
    )
    return saved + outcome.audioProblem?.let { " – " + resources.getString(it.label()) }.orEmpty()
}

/** Shows the result of "Add all to Anki", including any skipped grammar words or problems. */
private fun showAnkiMany(context: Context, outcome: AnkiOutcome.Many) {
    val resources = context.resources
    val stopped = outcome.stopped
    if (stopped != null && outcome.added == 0) {
        showAnkiResult(context, "", stopped)
    } else if (outcome.added == 0 && outcome.leftOut > 0) {
        val text = resources.getQuantityString(R.plurals.anki_only_grammar_left, outcome.leftOut, outcome.leftOut)
        Toast.makeText(context, text, Toast.LENGTH_LONG).show()
    } else {
        val added = resources.getQuantityString(
            R.plurals.anki_added_many,
            outcome.added,
            outcome.added,
        )
        val leftOut = if (outcome.leftOut > 0) {
            " – " + resources.getQuantityString(R.plurals.anki_left_out, outcome.leftOut, outcome.leftOut)
        } else {
            ""
        }
        val audio = outcome.audioProblem?.let { " – " + resources.getString(it.label()) }.orEmpty()
        Toast.makeText(context, added + leftOut + audio, Toast.LENGTH_LONG).show()
        if (stopped != null) showAnkiResult(context, "", stopped)
    }
}

/** Tells the result of a bulk Anki action or export that finished after the Words screen was left (from any thread). */
internal fun showAwayOutcome(context: Context, outcome: AnkiOutcome) {
    android.os.Handler(android.os.Looper.getMainLooper()).post {
        when (outcome) {
            is AnkiOutcome.Exported -> Toast.makeText(context, exportedMessage(context.resources, outcome), Toast.LENGTH_LONG).show()
            AnkiOutcome.ExportFailed -> Toast.makeText(context, R.string.anki_export_failed, Toast.LENGTH_LONG).show()
            is AnkiOutcome.Many -> showAnkiMany(context, outcome)
            else -> Unit
        }
    }
}
