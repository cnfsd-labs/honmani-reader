package app.honmani.reader.ui.words

import app.honmani.reader.data.review.ReviewSchedule
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import app.honmani.reader.ui.MessageHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.honmani.reader.data.library.BookEntity
import app.honmani.reader.data.review.ReviewCardEntity
import app.honmani.reader.data.review.ReviewRules
import app.honmani.reader.data.review.ReviewScope
import app.honmani.reader.data.review.ReviewState
import app.honmani.reader.data.words.WordEntity
import app.honmani.reader.data.words.WordLookupEntity
import app.honmani.reader.data.words.WordRepository
import app.honmani.reader.data.words.WordStatus
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.LocalPlatformActions
import app.honmani.reader.sharedui.platform.Messages
import app.honmani.reader.sharedui.platform.PlatformBackHandler
import app.honmani.reader.sharedui.platform.pluralOf
import app.honmani.reader.sharedui.platform.rememberMessages
import app.honmani.reader.sharedui.platform.rememberSavePicker
import app.honmani.reader.sharedui.platform.textOf
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_add
import app.honmani.reader.sharedui.resources.action_cancel
import app.honmani.reader.sharedui.resources.action_delete
import app.honmani.reader.sharedui.resources.action_undo
import app.honmani.reader.sharedui.resources.anki_add_all_text
import app.honmani.reader.sharedui.resources.anki_add_all_title
import app.honmani.reader.sharedui.resources.anki_added_many
import app.honmani.reader.sharedui.resources.anki_adding_progress
import app.honmani.reader.sharedui.resources.anki_export_failed
import app.honmani.reader.sharedui.resources.anki_export_file_name
import app.honmani.reader.sharedui.resources.anki_exported
import app.honmani.reader.sharedui.resources.anki_exported_package
import app.honmani.reader.sharedui.resources.anki_known_choose
import app.honmani.reader.sharedui.resources.anki_known_offer
import app.honmani.reader.sharedui.resources.anki_left_out
import app.honmani.reader.sharedui.resources.anki_only_grammar_left
import app.honmani.reader.sharedui.resources.anki_package_file_name
import app.honmani.reader.sharedui.resources.anki_package_progress
import app.honmani.reader.sharedui.resources.csv_words_exported
import app.honmani.reader.sharedui.resources.csv_words_file_name
import app.honmani.reader.sharedui.resources.known_title
import app.honmani.reader.sharedui.resources.review_title
import app.honmani.reader.sharedui.resources.search_history_cleared
import app.honmani.reader.sharedui.resources.stats_open_library
import app.honmani.reader.sharedui.resources.word_deleted
import app.honmani.reader.sharedui.resources.word_ignored
import app.honmani.reader.sharedui.resources.word_moved_to_learned
import app.honmani.reader.sharedui.resources.words_all_books
import app.honmani.reader.sharedui.resources.words_all_books_description
import app.honmani.reader.sharedui.resources.words_book_empty
import app.honmani.reader.sharedui.resources.words_card_hide
import app.honmani.reader.sharedui.resources.words_delete_many_text
import app.honmani.reader.sharedui.resources.words_delete_many_title
import app.honmani.reader.sharedui.resources.words_deleted_many
import app.honmani.reader.sharedui.resources.words_empty_known
import app.honmani.reader.sharedui.resources.words_empty_learning
import app.honmani.reader.sharedui.resources.words_filter_known
import app.honmani.reader.sharedui.resources.words_filter_learning
import app.honmani.reader.sharedui.resources.words_ignored_many
import app.honmani.reader.sharedui.resources.words_kind_all
import app.honmani.reader.sharedui.resources.words_kind_empty
import app.honmani.reader.sharedui.resources.words_moved_to_learned_many
import app.honmani.reader.sharedui.resources.words_moved_to_learning_many
import app.honmani.reader.sharedui.resources.words_not_reviewed_many
import app.honmani.reader.sharedui.resources.words_pick_book
import app.honmani.reader.sharedui.resources.words_put_off_many
import app.honmani.reader.sharedui.resources.words_reviewed_here
import app.honmani.reader.sharedui.resources.words_search_close
import app.honmani.reader.sharedui.resources.words_search_deck
import app.honmani.reader.sharedui.resources.words_search_empty
import app.honmani.reader.sharedui.resources.words_search_hint
import app.honmani.reader.sharedui.resources.words_search_open
import app.honmani.reader.sharedui.resources.words_starred_many
import app.honmani.reader.sharedui.resources.words_started_over_many
import app.honmani.reader.sharedui.resources.words_tab_dictionary
import app.honmani.reader.sharedui.resources.words_tab_list
import app.honmani.reader.sharedui.resources.words_tab_review_due
import app.honmani.reader.ui.ClearFocusWithKeyboard
import app.honmani.reader.ui.PageTabRow
import app.honmani.reader.ui.ProgressBar
import app.honmani.reader.ui.ShowOpened
import app.honmani.reader.ui.anki.KnownFromAnkiDialogs
import app.honmani.reader.ui.anki.label
import app.honmani.reader.ui.anki.rememberAnkiEnabled
import app.honmani.reader.ui.anki.rememberAnkiInstalled
import app.honmani.reader.ui.anki.rememberCardAccess
import app.honmani.reader.ui.anki.rememberKnownFromAnki
import app.honmani.reader.ui.anki.showAnkiCheck
import app.honmani.reader.ui.anki.showAnkiResult
import app.honmani.reader.ui.anki.showVoiceProblem
import app.honmani.reader.ui.decks.DeckImportSheet
import app.honmani.reader.ui.decks.DeckImportViewModel
import app.honmani.reader.ui.decks.DeckWordRow
import app.honmani.reader.ui.decks.ReviewDecks
import app.honmani.reader.ui.decks.searchDeck
import app.honmani.reader.ui.dismissOnTap
import app.honmani.reader.ui.keepTaps
import app.honmani.reader.ui.known.KnownWordsCard
import app.honmani.reader.ui.known.KnownWordsSheet
import app.honmani.reader.ui.known.rememberKnownCardShown
import app.honmani.reader.ui.nextPageInCycle
import app.honmani.reader.ui.reader.LookupPanel
import app.honmani.reader.ui.reader.PanelUndo
import app.honmani.reader.ui.reader.ReaderViewModel
import app.honmani.reader.ui.review.AskOnDialog
import app.honmani.reader.ui.review.ReadNext
import app.honmani.reader.ui.review.ReviewScopeChoice
import app.honmani.reader.ui.search.SearchViewModel
import app.honmani.reader.ui.stats.number
import app.honmani.reader.ui.text.rememberTypedText
import app.honmani.reader.ui.theme.CollectHaptics
import app.honmani.reader.ui.theme.CollectSounds
import app.honmani.reader.ui.theme.LocalMotionEnabled
import app.honmani.reader.ui.theme.MotionSpinner
import app.honmani.reader.ui.theme.ja
import app.honmani.reader.ui.theme.motionScrollToPage
import app.honmani.reader.ui.theme.motionSpatial
import app.honmani.reader.ui.theme.motionSpring
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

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
    /** New words the day's limit keeps for the next days, and allowing some of them today. */
    reviewHeld: Int = 0,
    reviewAgain: Int = 0,
    reviewForgotten: Int = 0,
    onLearnMore: () -> Unit = {},
    /** Ids of the words due today, marked with a dot in the list. */
    dueIds: Set<Long> = emptySet(),
    onStartReview: () -> Unit = {},
    /** The Review page's Stats button. */
    /** What the Review page offers when there is nothing to review; null: nothing. */
    readNext: ReadNext? = null,
    onReadNext: (ReadNext) -> Unit = {},
    reviewChoice: ReviewScopeChoice = ReviewScopeChoice(),
    /** Opens Settings → Dictionaries, from the Dictionary page while none is installed. */
    onOpenDictionaries: () -> Unit = {},
    /** The books and manga there are: a word's sentence from one of them offers "Open in book". */
    openable: OpenablePlaces = OpenablePlaces(),
    onOpenPlace: (WordPlace) -> Unit = {},
    /** Goes to the Library tab, from an empty word list. */
    onOpenLibrary: () -> Unit = {},
    viewModel: WordsViewModel = viewModel(factory = WordsViewModel.factory(LocalHonmaniContainer.current)),
    search: SearchViewModel = viewModel(factory = SearchViewModel.factory(LocalHonmaniContainer.current)),
    // Its own lookup panel, apart from the reader's: a search saves no word by itself.
    searchPanel: ReaderViewModel = viewModel(key = "search", factory = ReaderViewModel.searchFactory(LocalHonmaniContainer.current)),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val reviewRepository = LocalHonmaniContainer.current.reviewRepository
    val container = LocalHonmaniContainer.current
    val decks by container.deckStore.decks.collectAsStateWithLifecycle(emptyList())
    val deckImport: DeckImportViewModel = viewModel(factory = DeckImportViewModel.factory(container))
    val platform = LocalPlatformActions.current
    DeckImportSheet(deckImport)
    val reviewPace by remember(reviewRepository) { reviewRepository.observeSummary().map { it.millisPerCard } }.collectAsStateWithLifecycle(null)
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
            is WordChange.Learned -> stringResource(Res.string.word_moved_to_learned, it.expression)
            is WordChange.Deleted -> stringResource(Res.string.word_deleted, it.expression)
            is WordChange.Ignored -> stringResource(Res.string.word_ignored, it.expression)
            is WordChange.LearnedMany -> pluralStringResource(Res.plurals.words_moved_to_learned_many, it.ids.size, it.ids.size)
            is WordChange.LearningMany -> pluralStringResource(Res.plurals.words_moved_to_learning_many, it.ids.size, it.ids.size)
            is WordChange.IgnoredMany -> pluralStringResource(Res.plurals.words_ignored_many, it.ids.size, it.ids.size)
            is WordChange.NotReviewedMany -> pluralStringResource(Res.plurals.words_not_reviewed_many, it.ids.size, it.ids.size)
            is WordChange.Rescheduled -> pluralStringResource(if (it.startedOver) Res.plurals.words_started_over_many else Res.plurals.words_put_off_many, it.cards.size, it.cards.size)
            is WordChange.StarredMany -> pluralStringResource(Res.plurals.words_starred_many, it.ids.size, it.ids.size)
            is WordChange.DeletedMany -> pluralStringResource(Res.plurals.words_deleted_many, it.deleted.size, it.deleted.size)
        }
    }
    val undoLabel = stringResource(Res.string.action_undo)
    val messages = rememberMessages()
    val anki = rememberCardAccess()
    val ankiEnabled = rememberAnkiEnabled()
    val exportFile = rememberSavePicker("text/plain", viewModel::exportToFile)
    val exportPackage = rememberSavePicker("application/octet-stream", viewModel::exportPackage)
    val exportOwnPackage = rememberSavePicker("application/octet-stream") { viewModel.exportPackage(it, lookedUp = true) }
    val exportCsv = rememberSavePicker("text/csv", viewModel::exportCsv)
    LaunchedEffect(viewModel) {
        viewModel.ankiOutcomes.collect { outcome ->
            when (outcome) {
                is AnkiOutcome.One -> showAnkiResult(messages, outcome.expression, outcome.result)
                is AnkiOutcome.Many -> showAnkiMany(messages, outcome)
                is AnkiOutcome.Exported -> messages.show(exportedMessage(outcome))
                is AnkiOutcome.ReviewedHere -> messages.show(pluralOf(Res.plurals.words_reviewed_here, outcome.count, outcome.count))
                is AnkiOutcome.CsvExported -> messages.show(pluralOf(Res.plurals.csv_words_exported, outcome.count, outcome.count))
                is AnkiOutcome.Checked -> showAnkiCheck(messages, outcome.result)
                AnkiOutcome.ExportFailed ->
                    messages.show(textOf(Res.string.anki_export_failed))
            }
        }
    }
    val knownFromAnki = rememberKnownFromAnki("words")
    KnownFromAnkiDialogs(knownFromAnki)
    val ankiSettings = LocalHonmaniContainer.current.ankiSettings
    val offered by ankiSettings.knownFromAnkiOffered.collectAsStateWithLifecycle()
    // Only for readers who have AnkiDroid at all, and not under the card that offers the same and more.
    val offerKnown = rememberAnkiInstalled() && !rememberKnownCardShown() && !offered && !LocalPlatformActions.current.isDesktop
    var confirmAddAll by rememberSaveable { mutableStateOf(false) }
    if (confirmAddAll) {
        AlertDialog(
            onDismissRequest = { confirmAddAll = false },
            title = { Text(pluralStringResource(Res.plurals.anki_add_all_title, uiState.notInAnki, uiState.notInAnki)) },
            text = { Text(stringResource(Res.string.anki_add_all_text)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmAddAll = false
                    anki.whenReady(viewModel::addAllToAnki)
                }) { Text(stringResource(Res.string.action_add)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmAddAll = false }) { Text(stringResource(Res.string.action_cancel)) }
            },
        )
    }
    LaunchedEffect(current) {
        if (current != null && message != null) {
            // What changed many words, or a schedule, leaves more time to think again.
            val many = current is WordChange.Rescheduled || current is WordChange.LearnedMany || current is WordChange.IgnoredMany ||
                current is WordChange.NotReviewedMany || current is WordChange.DeletedMany
            val result = snackbarHostState.showSnackbar(message, undoLabel, duration = if (many) SnackbarDuration.Long else SnackbarDuration.Short)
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
        val paused by viewModel.pausedWords.collectAsStateWithLifecycle()
        IgnoredSheet(ignored, onUnignore = viewModel::unignore, onDismiss = { showIgnored = false }, paused = paused, onReviewAgain = viewModel::resumeReviews)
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
        searchPanel.ankiResults.collect { (expression, result) -> showAnkiResult(messages, expression, result) }
    }
    CollectHaptics(searchPanel.haptics)
    CollectSounds(searchPanel.sounds)
    CollectSounds(viewModel.sounds)
    LaunchedEffect(searchPanel) {
        searchPanel.voiceProblems.collect { showVoiceProblem(messages, it) }
    }
    // The search panel's changes get their own host, above the panel (the Scaffold's is under it).
    val panelSnackbar = remember { SnackbarHostState() }
    PanelUndo(searchPanel, panelSnackbar)
    // Back from Words or Dictionary goes to Review, the page the tab opens on, as Progress's sections go to the first.
    PlatformBackHandler(enabled = panel == null && pager.currentPage != WordsPage.REVIEW.ordinal) {
        scope.launch { pager.motionScrollToPage(WordsPage.REVIEW.ordinal, motion) }
    }
    // An open word closes first.
    PlatformBackHandler(enabled = panel == null && pager.currentPage == WordsPage.WORDS.ordinal && (uiState.expanded != null || uiState.readWord != null)) { viewModel.collapse() }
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
        // Review, Words and Dictionary, to tap or swipe between like Progress's sections.
        topBar = {
            PageTabRow(
                labels = WordsPage.entries.map { page ->
                    if (page == WordsPage.REVIEW && reviewDue + reviewNew > 0) {
                        stringResource(Res.string.words_tab_review_due, reviewDue + reviewNew)
                    } else {
                        stringResource(page.label)
                    }
                },
                selected = pager.currentPage,
                onSelect = { index ->
                    if (index == WordsPage.DICTIONARY.ordinal) focusWanted = true
                    scope.launch { pager.motionScrollToPage(index, motion) }
                },
            )
        },
        bottomBar = bottomBar,
        snackbarHost = { MessageHost(snackbarHostState) },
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
                    onReviewAgain = viewModel::resumeReviews,
                    onSort = viewModel::setSort,
                    onToggleSelected = viewModel::toggleSelected,
                    onSelectAll = viewModel::selectAll,
                    onClearSelection = viewModel::clearSelection,
                    onMarkLearnedMany = viewModel::markLearnedMany,
                    onMarkLearningMany = viewModel::markLearningMany,
                    onIgnoreMany = viewModel::ignoreMany,
                    onDontReviewMany = viewModel::dontReviewMany,
                    onRescheduleMany = viewModel::rescheduleMany,
                    onStarMany = viewModel::starMany,
                    onAddDeck = { scope.launch { platform.pickBookFile(listOf("apkg"))?.let(deckImport::open) } },
                    onDeleteMany = viewModel::deleteMany,
                    onShowIgnored = { showIgnored = true },
                    onAddToAnki = { word, lookup -> anki.whenReady { viewModel.addToAnki(word, lookup) } },
                    onAddAllToAnki = {
                        if (uiState.notInAnki > ADD_ALL_WITHOUT_ASKING) confirmAddAll = true else anki.whenReady(viewModel::addAllToAnki)
                    },
                    onExport = { exportFile(textOf(Res.string.anki_export_file_name)) },
                    onExportPackage = { exportPackage(textOf(Res.string.anki_package_file_name)) },
                    onExportOwnPackage = { exportOwnPackage(textOf(Res.string.anki_package_file_name)) },
                    onExportCsv = { exportCsv(textOf(Res.string.csv_words_file_name)) },
                    onShowSession = { showSession = true },
                    onShowHelp = { showHelp = true },
                    onCheckAnki = { anki.whenReady(viewModel::checkAgainstAnki) },
                    onReviewHere = viewModel::reviewHere,
                    offerKnown = offerKnown && ankiEnabled,
                    ankiEnabled = ankiEnabled,
                    onOfferKnown = knownFromAnki::start,
                    onDismissOffer = { ankiSettings.setKnownFromAnkiOffered(true) },
                    dueIds = dueIds,
                    openable = openable,
                    onOpenPlace = onOpenPlace,
                    onOpenDictionaries = onOpenDictionaries,
                    onOpenLibrary = onOpenLibrary,
                )
                WordsPage.REVIEW -> ReviewPage(
                    due = reviewDue,
                    newWords = reviewNew,
                    heldWords = reviewHeld,
                    againWords = reviewAgain,
                    forgotten = reviewForgotten,
                    onLearnMore = onLearnMore,
                    cardChanges = container.reviewRepository.changes,
                    starredLearning = uiState.learning.orEmpty().count { it.starred },
                    onStart = onStartReview,
                    choice = reviewChoice,
                    millisPerCard = reviewPace,
                    // Unknown until both lists are loaded: no flash of the empty page.
                    hasWords = uiState.learning?.isEmpty() != true || uiState.known?.isEmpty() != true,
                    readNext = readNext,
                    onReadNext = onReadNext,
                    daysToNext = container.reviewRepository::daysToNextReview,
                    decks = ReviewDecks(
                        decks = decks,
                        standing = container.reviewRepository::observeDeckProgress,
                        onAdd = { scope.launch { platform.pickBookFile(listOf("apkg"))?.let(deckImport::open) } },
                        onPause = { deck, paused -> container.applicationScope.launch { container.deckStore.setPaused(deck.id, paused) } },
                        onNewPerDay = { deck, count -> container.applicationScope.launch { container.deckStore.setNewPerDay(deck.id, count) } },
                        words = container.reviewRepository::observeDeckWords,
                        onKnow = { deck, card -> container.applicationScope.launch { container.reviewRepository.knowDeckWord(deck, card, container.reviewSettings.knownAfterDays.value) } },
                        onRemove = { deck ->
                            if ((reviewChoice.scope as? ReviewScope.Deck)?.let { it.id == deck.id || it.name == deck.name } == true) reviewChoice.onChange(ReviewScope.Due)
                            container.applicationScope.launch { container.deckStore.remove(deck.id) }
                        },
                    ),
                )
                WordsPage.DICTIONARY -> DictionaryPage(
                    padding = padding,
                    query = searchQuery,
                    results = searchResults,
                    words = searchWords,
                    history = history,
                    recentWords = remember(uiState.learning, uiState.known) {
                        recentlyLookedUp(uiState.learning.orEmpty() + uiState.known.orEmpty())
                    },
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
                                textOf(Res.string.search_history_cleared), undoLabel, duration = SnackbarDuration.Long,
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
        PlatformBackHandler { if (!searchPanel.back()) searchPanel.dismiss() }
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
                onSetMeaning = searchPanel::setMeaning,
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
    MessageHost(panelSnackbar, modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
    }
}

/** The pages of Words, in tab order. */
private enum class WordsPage(val label: StringResource) {
    REVIEW(Res.string.review_title),
    WORDS(Res.string.words_tab_list),
    DICTIONARY(Res.string.words_tab_dictionary),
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
    onReviewAgain: (id: Long) -> Unit = {},
    onSort: (WordFilter, WordSort) -> Unit = { _, _ -> },
    onToggleSelected: (id: Long) -> Unit = {},
    onSelectAll: (ids: Collection<Long>) -> Unit = {},
    onClearSelection: () -> Unit = {},
    onMarkLearnedMany: (ids: Collection<Long>) -> Unit = {},
    onMarkLearningMany: (ids: Collection<Long>) -> Unit = {},
    onIgnoreMany: (ids: Collection<Long>) -> Unit = {},
    onDontReviewMany: (ids: Collection<Long>) -> Unit = {},
    onRescheduleMany: (ids: Collection<Long>, day: LocalDate?) -> Unit = { _, _ -> },
    onStarMany: (ids: Collection<Long>) -> Unit = {},
    onAddDeck: (() -> Unit)? = null,
    onDeleteMany: (ids: Collection<Long>) -> Unit = {},
    onAddToAnki: (WordEntity, WordLookupEntity?) -> Unit,
    onAddAllToAnki: () -> Unit,
    onExport: () -> Unit,
    onExportPackage: () -> Unit,
    onExportOwnPackage: () -> Unit = {},
    onShowIgnored: () -> Unit = {},
    onQuery: (String) -> Unit = {},
    /** The library books with a lookup, offered by the book filter. */
    books: List<BookEntity> = emptyList(),
    onBook: (WordsBook?) -> Unit = {},
    onExportCsv: () -> Unit = {},
    onShowSession: () -> Unit = {},
    onShowHelp: () -> Unit = {},
    onCheckAnki: () -> Unit = {},
    onReviewHere: () -> Unit = {},
    offerKnown: Boolean = false,
    ankiEnabled: Boolean = true,
    onOfferKnown: () -> Unit = {},
    onDismissOffer: () -> Unit = {},
    dueIds: Set<Long> = emptySet(),
    openable: OpenablePlaces = OpenablePlaces(),
    onOpenPlace: (WordPlace) -> Unit = {},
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
        PlatformBackHandler(enabled = searchOpen, onBack = closeSearch)
        var pickBook by rememberSaveable { mutableStateOf(false) }
        val filter = uiState.filter
        val sort = uiState.sortOf(filter)
        var kind by rememberSaveable { mutableStateOf<WordKind?>(null) }
        var pickKind by remember { mutableStateOf(false) }
        val schedule = LocalHonmaniContainer.current.reviewSettings.schedule
        // The list as shown: searched, narrowed to a book or a kind and in the chosen order.
        val shownWords = remember(filter, uiState.learning, uiState.known, uiState.query, uiState.bookWords, sort, kind, uiState.cards.takeIf { kind != null || sort == WordSort.NEXT_REVIEW }, dueIds.takeIf { kind != null }) {
            (if (filter == WordFilter.LEARNING) uiState.learning else uiState.known)
                ?.let { list -> kind?.let { wanted -> list.filter { wanted.has(it, uiState.cards[it.id], it.id in dueIds) } } ?: list }
                ?.let { sortWords(filterByBook(filterWords(it, uiState.query), uiState.bookWords), sort) { uiState.cards.nextReview(it, schedule) } }
        }
        val listStates = WordFilter.entries.map { rememberLazyListState() }
        val activeListState = if (uiState.query.isNotEmpty() || uiState.book != null || kind != null) {
            remember(filter, uiState.query, uiState.book?.id, kind) { LazyListState() }
        } else {
            listStates[filter.ordinal]
        }
        val scope = rememberCoroutineScope()
        // The keyboard makes room for what a tapped word shows.
        val listFocus = LocalFocusManager.current
        // Words picked for a bulk action; only those on screen count.
        val selectedWords = remember(shownWords, uiState.selected) { shownWords.orEmpty().filter { it.id in uiState.selected } }
        val selecting = selectedWords.isNotEmpty()
        // Declared after the search's, so Back ends the picking first.
        PlatformBackHandler(enabled = selecting, onBack = onClearSelection)
        var choosingDay by rememberSaveable { mutableStateOf(false) }
        if (choosingDay && selecting) AskOnDialog(
            onPick = { day ->
                choosingDay = false
                onRescheduleMany(selectedWords.map { it.id }, day)
            },
            onDismiss = { choosingDay = false },
        )
        var confirmDelete by rememberSaveable { mutableStateOf(false) }
        if (confirmDelete && selecting) {
            val ids = selectedWords.map { it.id }
            AlertDialog(
                onDismissRequest = { confirmDelete = false },
                title = { Text(pluralStringResource(Res.plurals.words_delete_many_title, ids.size, ids.size)) },
                text = { Text(stringResource(Res.string.words_delete_many_text)) },
                confirmButton = {
                    TextButton(onClick = {
                        confirmDelete = false
                        onDeleteMany(ids)
                    }) { Text(stringResource(Res.string.action_delete), color = MaterialTheme.colorScheme.error) }
                },
                dismissButton = {
                    TextButton(onClick = { confirmDelete = false }) { Text(stringResource(Res.string.action_cancel)) }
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
                onDontReview = { onDontReviewMany(selectedWords.map { it.id }) }.takeIf { filter == WordFilter.LEARNING },
                onAskOn = { choosingDay = true },
                onStartOver = { onRescheduleMany(selectedWords.map { it.id }, null) },
                onStar = { onStarMany(selectedWords.filter { !it.starred }.map { it.id }) },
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
                val typed = rememberTypedText(uiState.query)
                ClearFocusWithKeyboard()
                OutlinedTextField(
                    value = typed.field,
                    onValueChange = { value -> typed.type(value)?.let(onQuery) },
                    singleLine = true,
                    placeholder = { Text(stringResource(Res.string.words_search_hint), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    trailingIcon = {
                        IconButton(onClick = closeSearch) {
                            Icon(Icons.Filled.Close, contentDescription = stringResource(Res.string.words_search_close))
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
                            colors = selectedChipColors(),
                        )
                    }
                }
                IconButton(onClick = {
                    searchOpen = true
                    requestFilterFocus = true
                }) {
                    Icon(Icons.Filled.Search, contentDescription = stringResource(Res.string.words_search_open))
                }
            }
            val shown = if (uiState.filter == WordFilter.LEARNING) uiState.learning else uiState.known
            var sortOpen by remember { mutableStateOf(false) }
            WordSortMenu(filter = filter, current = sort, expanded = sortOpen, onDismiss = { sortOpen = false }, onSelect = {
                onSort(filter, it)
                // The new order starts at the top.
                scope.launch { activeListState.scrollToItem(0) }
            })
            WordKindMenu(kind, expanded = pickKind, onDismiss = { pickKind = false }, onSelect = { kind = it })
            WordsMenu(
                onSort = { sortOpen = true },
                onPickKind = { pickKind = true },
                onAddDeck = onAddDeck,
                onShowHelp = onShowHelp,
                onShowSession = onShowSession,
                onShowIgnored = onShowIgnored,
                onPickBook = if (books.isNotEmpty()) ({ pickBook = true }) else null,
                onExport = onExport,
                onExportPackage = onExportPackage,
                onExportOwnPackage = onExportOwnPackage.takeIf { shown.orEmpty().let { list -> list.any { it.lookupCount == 0 } && list.any { it.lookupCount > 0 } } },
                onExportCsv = onExportCsv,
                ankiEnabled = ankiEnabled,
                // Null while there is nothing to add or Anki is at work.
                onAddAllToAnki = onAddAllToAnki.takeIf { filter == WordFilter.LEARNING && uiState.ankiProgress == null && uiState.notInAnki > 0 },
                notInAnki = uiState.notInAnki,
                onCheckAnki = onCheckAnki.takeIf { !uiState.checkingAnki && uiState.ankiProgress == null },
                onReviewHere = onReviewHere.takeIf { uiState.waitingForAnki.isNotEmpty() },
                waitingForAnki = uiState.waitingForAnki.size,
                onOpenDictionaries = onOpenDictionaries,
                exportEnabled = !shown.isNullOrEmpty() && uiState.ankiProgress == null,
            )
        }
        kind?.let { wanted ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 16.dp, end = 4.dp)) {
                InputChip(selected = true, onClick = { pickKind = true }, label = { Text("${stringResource(wanted.label)} · ${number(shownWords.orEmpty().size.toLong())}", maxLines = 1) })
                IconButton(onClick = { kind = null }) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(Res.string.words_kind_all), modifier = Modifier.size(18.dp))
                }
            }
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
                        contentDescription = stringResource(Res.string.words_all_books_description),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
        if (pickBook) {
            BookPickerDialog(
                books = books,
                title = stringResource(Res.string.words_pick_book),
                allLabel = stringResource(Res.string.words_all_books),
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
                        if (uiState.savingPackage) Res.string.anki_package_progress else Res.string.anki_adding_progress,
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
            narrowed = kind != null,
            selecting = selecting,
            selected = uiState.selected,
            onToggleSelected = onToggleSelected,
            // Known from reading alone: never looked up, so in no book.
            knownByReading = if (filter == WordFilter.KNOWN && uiState.book == null && kind == null) filterReadWords(uiState.knownByReading, uiState.query) else emptyList(),
            uiState = uiState,
            now = now,
            dueIds = dueIds,
            onToggleExpanded = { listFocus.clearFocus(); onToggleExpanded(it) },
            onToggleReadWord = { listFocus.clearFocus(); onToggleReadWord(it) },
            onSetStarred = onSetStarred,
            onMarkLearned = onMarkLearned,
            onMarkLearning = onMarkLearning,
            onDelete = onDelete,
            onIgnore = onIgnore,
            onReviewAgain = onReviewAgain,
            onAddToAnki = onAddToAnki,
            offerKnown = offerKnown,
            ankiEnabled = ankiEnabled,
            onOfferKnown = onOfferKnown,
            onDismissOffer = onDismissOffer,
            openable = openable,
            onOpenPlace = onOpenPlace,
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

/** Whether to ask which of the words looked up become cards: once, when there are a few of them and a review has shown what a card is. */
@Composable
private fun asksLookups(learning: List<WordEntity>?): Boolean {
    val container = LocalHonmaniContainer.current
    val settings = container.reviewSettings
    val reviewed by produceState(false) { value = container.reviewRepository.anyReviews() }
    val asked by settings.askedLookups.collectAsStateWithLifecycle()
    val starredOnly by settings.newStarredOnly.collectAsStateWithLifecycle()
    return reviewed && !asked && !starredOnly && learning.orEmpty().count { it.lookupCount > 0 && !it.starred } >= ASK_AFTER_LOOKUPS
}

private const val ASK_AFTER_LOOKUPS = 2

/** One of the two lists: [words] saved, then (known list) [knownByReading]. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WordList(
    filter: WordFilter,
    listState: LazyListState,
    words: List<WordEntity>?,
    /** Only one kind of words is shown. */
    narrowed: Boolean,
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
    onReviewAgain: (id: Long) -> Unit = {},
    onAddToAnki: (WordEntity, WordLookupEntity?) -> Unit,
    offerKnown: Boolean = false,
    ankiEnabled: Boolean = true,
    onOfferKnown: () -> Unit = {},
    onDismissOffer: () -> Unit = {},
    openable: OpenablePlaces = OpenablePlaces(),
    onOpenPlace: (WordPlace) -> Unit = {},
    onOpenDictionaries: (() -> Unit)? = null,
    onOpenLibrary: () -> Unit = {},
) {
    // The empty Known list offers the way to fill it without reading: tell Honmani what is known already.
    var showKnown by rememberSaveable { mutableStateOf(false) }
    if (showKnown) KnownWordsSheet(onDismiss = { showKnown = false }, onOpenDictionaries = onOpenDictionaries)
    // A changed list stays where it is: by itself it would follow the first row on screen to its new place.
    val order = words?.map { it.id }
    remember(listState, order) {
        Snapshot.withoutReadObservation { listState.requestScrollToItem(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset) }
        order
    }
    ShowOpened(listState, uiState.expanded)
    // A search finds the words of Anki decks that have not come up yet as well.
    val container = LocalHonmaniContainer.current
    val asksLookups = asksLookups(uiState.learning)
    val decks by container.deckStore.decks.collectAsStateWithLifecycle(emptyList())
    val waiting = remember(decks, uiState.query, uiState.book, uiState.learning, uiState.known) {
        if (uiState.query.isBlank() || uiState.book != null || decks.isEmpty()) {
            emptyList()
        } else {
            val saved = (uiState.learning.orEmpty() + uiState.known.orEmpty()).mapTo(HashSet()) { WordRepository.key(it.expression, it.reading) }
            decks.map { deck -> deck to searchDeck(deck.cards, uiState.query).filter { it.key !in saved }.take(DECK_WORDS_FOUND) }.filter { it.second.isNotEmpty() }
        }
    }
    when {
        words == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            MotionSpinner()
        }
        words.isEmpty() && knownByReading.isEmpty() && waiting.isEmpty() && uiState.query.isNotBlank() -> Text(
            text = stringResource(Res.string.words_search_empty, uiState.query.trim()),
            style = MaterialTheme.typography.bodyMedium.ja(),
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
        )
        else -> LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 8.dp), modifier = Modifier.fillMaxSize()) {
            val isEmpty = words.isEmpty() && knownByReading.isEmpty() && waiting.isEmpty()
            if (filter == WordFilter.LEARNING && uiState.query.isBlank() && uiState.book == null && asksLookups) {
                item(key = "lookups") {
                    Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) { LookupsQuestion(container.reviewSettings::answerLookups) }
                }
            }
            if (filter == WordFilter.LEARNING && uiState.query.isBlank() && uiState.book == null && offerKnown && !asksLookups) {
                item(key = "offerKnown") {
                    // Fades out when closed; still in E-ink mode. Settings > Anki and Words ⋮ keep the action.
                    Column(
                        if (LocalMotionEnabled.current) {
                            Modifier.animateItem(fadeInSpec = motionSpring(), placementSpec = motionSpring(), fadeOutSpec = motionSpring())
                        } else {
                            Modifier
                        },
                    ) {
                        Row(modifier = Modifier.padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                            // The offer in two lines at a large font, so it can always be closed.
                            FlowRow(itemVerticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Text(stringResource(Res.string.anki_known_offer), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                TextButton(onClick = onOfferKnown) { Text(stringResource(Res.string.anki_known_choose)) }
                            }
                            IconButton(onClick = onDismissOffer) {
                                Icon(Icons.Filled.Close, contentDescription = stringResource(Res.string.words_card_hide))
                            }
                        }
                        HorizontalDivider()
                    }
                }
            }
            // One request at a time.
            if (filter == WordFilter.LEARNING && uiState.query.isBlank() && uiState.book == null && !narrowed && !asksLookups) {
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
                            text = if (narrowed) {
                                stringResource(Res.string.words_kind_empty)
                            } else if (uiState.book != null) {
                                stringResource(Res.string.words_book_empty, uiState.book.title)
                            } else {
                                stringResource(emptyText(filter))
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                        )
                        val offerKnownSheet = filter == WordFilter.KNOWN && uiState.book == null && !narrowed
                        if (offerKnownSheet) {
                            Button(onClick = { showKnown = true }) { Text(stringResource(Res.string.known_title)) }
                            TextButton(onClick = onOpenLibrary) { Text(stringResource(Res.string.stats_open_library)) }
                        } else {
                            Button(onClick = onOpenLibrary) { Text(stringResource(Res.string.stats_open_library)) }
                        }
                    }
                }
            }
            items(words, key = { it.id }) { word ->
                val expanded = word.id == uiState.expanded
                // Removals and reorders glide; still in E-ink mode.
                Column(if (LocalMotionEnabled.current) Modifier.animateItem() else Modifier) {
                    val allLookups = if (expanded) uiState.lookups.filter { it.wordId == word.id } else emptyList()
                    val place = OpenInBook.placeOf(allLookups, openable)
                    val lookups = distinctSentences(allLookups)
                    WordRow(
                        word = word,
                        now = now,
                        savedDate = uiState.sortOf(filter).let { it == WordSort.NEWEST || it == WordSort.OLDEST },
                        steps = if (filter == WordFilter.LEARNING) uiState.steps[word.id] else null,
                        memory = if (filter == WordFilter.LEARNING) uiState.memory[word.id] else null,
                        frequency = uiState.frequencies[word.id],
                        due = word.id in dueIds,
                        card = uiState.cards[word.id],
                        onReviewAgain = { onReviewAgain(word.id) },
                        showNext = uiState.sortOf(filter) == WordSort.NEXT_REVIEW,
                        canMarkLearned = filter != WordFilter.KNOWN,
                        expanded = expanded,
                        lookups = lookups,
                        onOpenPlace = place?.let { { onOpenPlace(it) } },
                        placeIsManga = place is WordPlace.Manga,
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
            for ((deck, cards) in waiting) {
                item(key = "deck:" + deck.id) {
                    Text(
                        stringResource(Res.string.words_search_deck, deck.name),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp).semantics { heading() },
                    )
                }
                items(cards, key = { "deck:" + deck.id + ":" + it.key }) { card ->
                    DeckWordRow(deck, card, status = null) { container.applicationScope.launch { container.reviewRepository.knowDeckWord(deck, card, container.reviewSettings.knownAfterDays.value) } }
                }
            }
        }
    }
}

/** When a word is asked next; null if it is not in the reviews. */
private fun Map<Long, ReviewCardEntity>.nextReview(word: WordEntity, schedule: ReviewSchedule): Long? =
    get(word.id)?.takeIf { it.state == ReviewState.REVIEW && !schedule.retires(it) }?.let { maxOf(it.due, it.buriedUntil ?: 0) }

private fun filterLabel(filter: WordFilter) = when (filter) {
    WordFilter.LEARNING -> Res.string.words_filter_learning
    WordFilter.KNOWN -> Res.string.words_filter_known
}

private fun emptyText(filter: WordFilter) = when (filter) {
    WordFilter.LEARNING -> Res.string.words_empty_learning
    WordFilter.KNOWN -> Res.string.words_empty_known
}


/** What an export saved, with why cards have no audio, if so. */
private fun exportedMessage(outcome: AnkiOutcome.Exported): String {
    val saved = pluralOf(
        if (outcome.packaged) Res.plurals.anki_exported_package else Res.plurals.anki_exported,
        outcome.count,
        outcome.count,
    )
    return saved + outcome.audioProblem?.let { " – " + textOf(it.label()) }.orEmpty()
}

/** Shows the result of "Add all to Anki", including any skipped grammar words or problems. */
private fun showAnkiMany(messages: Messages, outcome: AnkiOutcome.Many) {
    val stopped = outcome.stopped
    if (stopped != null && outcome.added == 0) {
        showAnkiResult(messages, "", stopped)
    } else if (outcome.added == 0 && outcome.leftOut > 0) {
        val text = pluralOf(Res.plurals.anki_only_grammar_left, outcome.leftOut, outcome.leftOut)
        messages.show(text)
    } else {
        val added = pluralOf(
            Res.plurals.anki_added_many,
            outcome.added,
            outcome.added,
        )
        val leftOut = if (outcome.leftOut > 0) {
            " – " + pluralOf(Res.plurals.anki_left_out, outcome.leftOut, outcome.leftOut)
        } else {
            ""
        }
        val audio = outcome.audioProblem?.let { " – " + textOf(it.label()) }.orEmpty()
        messages.show(added + leftOut + audio)
        if (stopped != null) showAnkiResult(messages, "", stopped)
    }
}

/** Tells the result of a bulk Anki action or export that finished after the Words screen was left (from any thread). */
internal fun showAwayOutcome(messages: Messages, outcome: AnkiOutcome) {
    when (outcome) {
        is AnkiOutcome.Exported -> messages.show(exportedMessage(outcome))
        AnkiOutcome.ExportFailed -> messages.show(textOf(Res.string.anki_export_failed))
        is AnkiOutcome.Many -> showAnkiMany(messages, outcome)
        else -> Unit
    }
}


/** So many words of one Anki deck a search shows; the deck's own list has them all. */
private const val DECK_WORDS_FOUND = 30
