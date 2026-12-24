package app.honmani.reader.ui.words

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.honmani.reader.data.HonmaniDatabase
import app.honmani.reader.data.dictionary.DictionaryImporter
import app.honmani.reader.data.dictionary.index
import app.honmani.reader.data.dictionary.writeZip
import app.honmani.reader.anki.AnkiResult
import app.honmani.reader.anki.VoiceProblem
import app.honmani.reader.data.words.LookedUpWord
import app.honmani.reader.data.words.WordEntity
import app.honmani.reader.data.words.WordStatus
import app.honmani.reader.data.words.WordStep
import app.honmani.reader.data.words.WordRepository
import app.honmani.reader.lookup.DictionaryLookup
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import java.time.ZoneId
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class WordsViewModelTest {
    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var database: HonmaniDatabase
    private lateinit var repository: WordRepository
    private val showFrequency = MutableStateFlow(true)

    // The view models are cleared (and their work awaited) before the database closes: a list
    // kept alive by its 5 s WhileSubscribed, or a write still running, would otherwise fail on the
    // closed database and surface in a later test as "uncaught exceptions before test".
    private val store = ViewModelStore()
    private val owned = mutableListOf<WordsViewModel>()

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            HonmaniDatabase::class.java,
        ).allowMainThreadQueries().build()
        repository = WordRepository(database)
    }

    @After
    fun tearDown() {
        store.clear()
        runBlocking { withTimeout(5_000) { owned.forEach { it.viewModelScope.coroutineContext.job.join() } } }
        database.close()
        Dispatchers.resetMain()
    }

    private fun lookedUp(expression: String) = LookedUpWord(
        expression = expression,
        reading = "よみ",
        gloss = "gloss",
        surface = expression,
        sentence = "${expression}だ。",
        surfaceStart = 0,
        bookId = null,
        bookTitle = null,
    )

    private fun viewModel(
        addCardDeferred: suspend (WordEntity, MutableMap<Long, Long>, Boolean) -> AnkiResult = { _, _, _ -> AnkiResult.Refused },
        markInAnki: suspend (Map<Long, Long>) -> Unit = {},
        writeDocument: suspend (String, String) -> Unit = { _, _ -> },
        libraryBookIds: Flow<Set<Long>?> = flowOf(null),
        writePackage: suspend (String, List<WordEntity>, (Int) -> Unit) -> VoiceProblem? = { _, _, _ -> null },
        deleteDocument: suspend (String) -> Unit = {},
        reportAway: (AnkiOutcome) -> Unit = {},
        longRunning: CoroutineScope? = null,
        savedSorts: Map<WordFilter, WordSort> = emptyMap(),
        saveSort: (WordFilter, WordSort) -> Unit = { _, _ -> },
        progressOf: suspend (Collection<Long>) -> Map<Long, WordStep> = { emptyMap() },
        revertProgress: suspend (Map<Long, WordStep?>) -> Unit = {},
    ): WordsViewModel {
        val lookup = DictionaryLookup(
            database.dictionaryDao(),
            database.termDao(),
            database.termMetaDao(),
            database.kanjiDao(),
        )
        val model = WordsViewModel(
            repository = repository,
            writeDocument = writeDocument,
            addCardDeferred = addCardDeferred,
            markInAnki = markInAnki,
            zone = { ZoneId.of("UTC") },
            showFrequency = showFrequency,
            frequencyOf = { words -> lookup.frequencies(words) },
            libraryBookIds = libraryBookIds,
            writePackage = writePackage,
            deleteDocument = deleteDocument,
            reportAway = reportAway,
            longRunning = longRunning,
            savedSorts = savedSorts,
            saveSort = saveSort,
            progressOf = progressOf,
            revertProgress = revertProgress,
            work = EmptyCoroutineContext,
        )
        owned += model
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = model as T
        }
        return ViewModelProvider(store, factory)["model${owned.size}", WordsViewModel::class.java]
    }

    @Test
    fun theBookFilterShowsTheWordsLookedUpInThatBookEachInEveryBookItWasIn() = runTest {
        repository.record(lookedUp("猫").copy(bookId = 1, bookTitle = "A"))
        repository.record(lookedUp("犬").copy(bookId = 2, bookTitle = "B"))
        repository.record(lookedUp("鳥").copy(bookId = 1, bookTitle = "A"))
        repository.record(lookedUp("鳥").copy(sentence = "鳥が飛ぶ。", bookId = 2, bookTitle = "B"))
        repository.record(lookedUp("魚"))
        val viewModel = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        fun shown(state: WordsUiState) = filterByBook(state.learning!!, state.bookWords).map { it.expression }.toSet()

        val all = viewModel.uiState.first { it.learning?.size == 4 && it.lookedUpBooks.isNotEmpty() }
        assertEquals(setOf(1L, 2L), all.lookedUpBooks)
        assertEquals(setOf("猫", "犬", "鳥", "魚"), shown(all))

        viewModel.setBook(WordsBook(1, "A"))
        assertEquals(setOf("猫", "鳥"), shown(viewModel.uiState.first { it.book?.id == 1L && it.bookWords != null }))

        viewModel.setBook(WordsBook(2, "B"))
        assertEquals(setOf("犬", "鳥"), shown(viewModel.uiState.first { it.book?.id == 2L && it.bookWords != null }))

        viewModel.setBook(null)
        assertEquals(setOf("猫", "犬", "鳥", "魚"), shown(viewModel.uiState.first { it.book == null }))
    }

    @Test
    fun aChosenBookRemovedFromTheLibrary_leavesTheBookFilter() = runTest {
        repository.record(lookedUp("猫").copy(bookId = 1, bookTitle = "A"))
        repository.record(lookedUp("犬"))
        val library = MutableStateFlow<Set<Long>?>(setOf(1L))
        val viewModel = viewModel(libraryBookIds = library)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        viewModel.uiState.first { it.learning?.size == 2 }

        viewModel.setBook(WordsBook(1, "A"))
        viewModel.uiState.first { it.book?.id == 1L && it.bookWords != null }

        library.value = emptySet()
        val after = viewModel.uiState.first { it.book == null }
        assertEquals(null, after.bookWords)
        // Back in the library (a restore): the filter stays off until chosen again.
        library.value = setOf(1L)
        assertEquals(null, viewModel.uiState.first().book)
    }

    private fun kotlinx.coroutines.test.TestScope.collecting(viewModel: WordsViewModel) {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
    }

    @Test
    fun movingSeveralPickedWordsToKnownIsOneChangeAndOneUndo() = runTest {
        listOf("猫", "犬", "鳥").forEach { repository.record(lookedUp(it)) }
        val viewModel = viewModel()
        collecting(viewModel)
        val ids = viewModel.uiState.first { it.learning?.size == 3 }.learning!!.map { it.id }.take(2)

        viewModel.markLearnedMany(ids)
        val change = viewModel.changes.first()
        assertEquals(WordChange.LearnedMany(ids), change)
        val moved = viewModel.uiState.first { it.learning?.size == 1 }
        assertEquals(ids.toSet(), moved.known!!.map { it.id }.toSet())

        viewModel.undo(change)
        viewModel.uiState.first { it.learning?.size == 3 }
    }

    /** Waits in real time (the undo runs on the database's threads) until [done]. */
    private suspend fun waitFor(done: () -> Boolean) = withContext(Dispatchers.Default) {
        withTimeout(5_000) { while (!done()) delay(10) }
    }

    @Test
    fun undoingMarkAsLearnedPutsTheReadingProgressBack() = runTest {
        listOf("猫", "犬").forEach { repository.record(lookedUp(it)) }
        val stored = HashMap<Long, WordStep>()
        val reverted = ArrayList<Map<Long, WordStep?>>()
        val viewModel = viewModel(
            progressOf = { ids -> stored.filterKeys { it in ids } },
            revertProgress = { reverted += it },
        )
        collecting(viewModel)
        val words = viewModel.uiState.first { it.learning?.size == 2 }.learning!!
        val (cat, dog) = words.sortedBy { it.id }
        stored[cat.id] = WordStep(steps = 1, reads = 4, lookups = 1, learned = false)

        viewModel.markLearned(cat)
        val one = viewModel.changes.first()
        viewModel.undo(one)
        viewModel.uiState.first { it.learning?.size == 2 }
        waitFor { reverted.size == 1 }
        assertEquals(mapOf(cat.id to stored[cat.id]), reverted.single())

        // A word with no stored progress yet goes back to none, so it is worked out afresh.
        viewModel.markLearnedMany(listOf(cat.id, dog.id))
        val many = viewModel.changes.first()
        viewModel.undo(many)
        viewModel.uiState.first { it.learning?.size == 2 }
        waitFor { reverted.size == 2 }
        assertEquals(mapOf(cat.id to stored[cat.id], dog.id to null), reverted.last())
    }

    @Test
    fun deletingSeveralPickedWordsCanBeUndoneWithTheirLookups() = runTest {
        listOf("猫", "犬", "鳥").forEach { repository.record(lookedUp(it)) }
        val viewModel = viewModel()
        collecting(viewModel)
        val ids = viewModel.uiState.first { it.learning?.size == 3 }.learning!!.map { it.id }.take(2)

        viewModel.deleteMany(ids)
        val change = viewModel.changes.first() as WordChange.DeletedMany
        assertEquals(ids.toSet(), change.deleted.map { it.word.id }.toSet())
        viewModel.uiState.first { it.learning?.size == 1 }

        viewModel.undo(change)
        val back = viewModel.uiState.first { it.learning?.size == 3 }
        assertEquals(setOf("猫", "犬", "鳥"), back.learning!!.map { it.expression }.toSet())
        assertEquals(1, repository.latestLookups(ids.first()).size)
    }

    @Test
    fun ignoringSeveralPickedWordsTakesThemOutOfTheListAndUndoBringsThemBack() = runTest {
        listOf("猫", "犬").forEach { repository.record(lookedUp(it)) }
        val viewModel = viewModel()
        collecting(viewModel)
        val ids = viewModel.uiState.first { it.learning?.size == 2 }.learning!!.map { it.id }

        viewModel.ignoreMany(ids)
        val change = viewModel.changes.first()
        assertEquals(WordChange.IgnoredMany(ids), change)
        viewModel.uiState.first { it.learning?.isEmpty() == true }

        viewModel.undo(change)
        viewModel.uiState.first { it.learning?.size == 2 }
    }

    @Test
    fun thePickedWordsAreDroppedWhenTheListOrItsSearchChangesOrAnActionRuns() = runTest {
        listOf("猫", "犬").forEach { repository.record(lookedUp(it)) }
        val viewModel = viewModel()
        collecting(viewModel)
        val ids = viewModel.uiState.first { it.learning?.size == 2 }.learning!!.map { it.id }

        viewModel.toggleSelected(ids[0])
        viewModel.toggleSelected(ids[1])
        assertEquals(ids.toSet(), viewModel.uiState.first { it.selected.size == 2 }.selected)
        viewModel.toggleSelected(ids[0])
        assertEquals(setOf(ids[1]), viewModel.uiState.first { it.selected.size == 1 }.selected)

        viewModel.selectAll(ids)
        viewModel.uiState.first { it.selected.size == 2 }
        viewModel.setQuery("猫")
        viewModel.uiState.first { it.selected.isEmpty() }

        viewModel.selectAll(ids)
        viewModel.uiState.first { it.selected.size == 2 }
        viewModel.setFilter(WordFilter.KNOWN)
        viewModel.uiState.first { it.selected.isEmpty() }

        viewModel.selectAll(ids)
        viewModel.uiState.first { it.selected.size == 2 }
        viewModel.markLearningMany(ids)
        viewModel.uiState.first { it.selected.isEmpty() }
    }

    @Test
    fun eachListRemembersItsOwnSortOrder() = runTest {
        val viewModel = viewModel()
        collecting(viewModel)
        val start = viewModel.uiState.first()
        assertEquals(WordSort.PRIORITY, start.sortOf(WordFilter.LEARNING))
        assertEquals(WordSort.READING, start.sortOf(WordFilter.KNOWN))

        viewModel.setSort(WordFilter.LEARNING, WordSort.NEWEST)
        val after = viewModel.uiState.first { it.sortOf(WordFilter.LEARNING) == WordSort.NEWEST }
        assertEquals(WordSort.READING, after.sortOf(WordFilter.KNOWN))
    }

    @Test
    fun aChosenSortOrderIsKeptAndTheKeptOneComesBack() = runTest {
        val saved = HashMap<WordFilter, WordSort>()
        val viewModel = viewModel(savedSorts = mapOf(WordFilter.KNOWN to WordSort.RECENT), saveSort = { filter, sort -> saved[filter] = sort })
        collecting(viewModel)
        val start = viewModel.uiState.first()
        assertEquals(WordSort.PRIORITY, start.sortOf(WordFilter.LEARNING))
        assertEquals(WordSort.RECENT, start.sortOf(WordFilter.KNOWN))

        viewModel.setSort(WordFilter.LEARNING, WordSort.OLDEST)
        assertEquals(mapOf(WordFilter.LEARNING to WordSort.OLDEST), saved)
    }

    @Test
    fun savedWordsShowTheirFrequencyOnlyWhenSwitchedOnAndKnownToTheDictionary() = runTest {
        repository.record(lookedUp("猫"))
        repository.record(lookedUp("犬"))
        val files = mapOf(
            "index.json" to index("Jiten", extra = ",\"frequencyMode\":\"rank-based\""),
            "term_meta_bank_1.json" to """[["猫","freq",{"frequency":{"value":727,"displayValue":"727"}}]]""",
        )
        DictionaryImporter(database).import(writeZip(temp.root, files, "jiten.zip"))
        val viewModel = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

        val shown = viewModel.uiState.first { it.frequencies.isNotEmpty() }

        // Only the word the dictionary knows gets a badge.
        val cat = shown.learning!!.single { it.expression == "猫" }
        assertEquals(mapOf(cat.id to "727"), shown.frequencies.mapValues { it.value.display })

        showFrequency.value = false
        viewModel.uiState.first { it.frequencies.isEmpty() }
    }

    @Test
    fun addAllToAnkiWritesTheMarksInChunksNotOneByOne() = runTest {
        repeat(120) { repository.record(lookedUp("語$it")) }
        val written = mutableListOf<Map<Long, Long>>()
        val viewModel = viewModel(
            addCardDeferred = { word, marks, _ ->
                marks[word.id] = word.id + 1000
                AnkiResult.Added(word.id + 1000)
            },
            markInAnki = { written += it; repository.setAnkiNotes(it) },
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        viewModel.uiState.first { it.learning?.size == 120 }

        viewModel.addAllToAnki()
        val outcome = viewModel.ankiOutcomes.first()

        assertEquals(AnkiOutcome.Many(120, null, null, 0), outcome)
        assertEquals(listOf(50, 50, 20), written.map { it.size })
        assertEquals(120, repository.learning.first().count { it.ankiNoteId != null })
    }

    @Test
    fun theCsvExportHoldsEverySavedWordNotJustTheListShown() = runTest {
        repository.record(lookedUp("猫"))
        repository.record(lookedUp("犬"))
        repository.markLearned(repository.learning.first().first { it.expression == "犬" }.id)
        var written = ""
        val viewModel = viewModel(writeDocument = { _, text -> written = text })

        viewModel.exportCsv("content://x/y")

        assertEquals(AnkiOutcome.CsvExported(2), viewModel.ankiOutcomes.first())
        val rows = written.trimEnd().split("\r\n")
        assertEquals(3, rows.size)
        assertEquals(setOf("猫", "犬"), rows.drop(1).map { it.substringBefore(',') }.toSet())
    }

    @Test
    fun addAllToAnkiStopsAskingTheVoiceAfterItFailedOnce() = runTest {
        repeat(3) { repository.record(lookedUp("語$it")) }
        val asked = mutableListOf<Boolean>()
        val viewModel = viewModel(
            addCardDeferred = { word, marks, speak ->
                asked += speak
                marks[word.id] = word.id + 1000
                AnkiResult.Added(word.id + 1000, if (speak) VoiceProblem.NETWORK else null)
            },
            markInAnki = { repository.setAnkiNotes(it) },
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        viewModel.uiState.first { it.learning?.size == 3 }

        viewModel.addAllToAnki()

        assertEquals(AnkiOutcome.Many(3, null, VoiceProblem.NETWORK, 0), viewModel.ankiOutcomes.first())
        assertEquals(listOf(true, false, false), asked)
    }

    @Test
    fun aFailedPackageExportDeletesTheDocument_andSaysSo() = runTest {
        repository.record(lookedUp("猫"))
        val deleted = mutableListOf<String>()
        val viewModel = viewModel(
            writePackage = { _, _, _ -> throw java.io.IOException("disk full") },
            deleteDocument = { deleted += it },
        )

        viewModel.exportPackage("content://x/p")

        assertEquals(AnkiOutcome.ExportFailed, viewModel.ankiOutcomes.first())
        assertEquals(listOf("content://x/p"), deleted)
    }

    @Test
    fun aPackageExportGoesOnAfterTheScreenIsLeft_andTellsItsResult() = runTest {
        repository.record(lookedUp("猫"))
        val scope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher(testScheduler))
        val gate = CompletableDeferred<Unit>()
        val deleted = mutableListOf<String>()
        val reported = CompletableDeferred<AnkiOutcome>()
        val viewModel = viewModel(
            writePackage = { _, list, _ -> gate.await(); assertEquals(1, list.size); null },
            deleteDocument = { deleted += it },
            reportAway = { reported.complete(it) },
            longRunning = scope,
        )

        viewModel.exportPackage("content://x/p")
        store.clear()
        gate.complete(Unit)

        assertEquals(AnkiOutcome.Exported(1, packaged = true, audioProblem = null), reported.await())
        assertEquals(emptyList<String>(), deleted)
        scope.cancel()
    }

    @Test
    fun aStoppedPackageExportDeletesTheDocument() = runTest {
        repository.record(lookedUp("猫"))
        val scope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher(testScheduler))
        val deleted = mutableListOf<String>()
        val viewModel = viewModel(
            writePackage = { _, _, _ -> awaitCancellation() },
            deleteDocument = { deleted += it },
            longRunning = scope,
        )

        viewModel.exportPackage("content://x/p")
        scope.coroutineContext.job.cancelAndJoin()

        assertEquals(listOf("content://x/p"), deleted)
    }

    @Test
    fun addAllToAnkiGoesOnAfterTheScreenIsLeft_andTellsItsResult() = runTest {
        repository.record(lookedUp("猫"))
        val scope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher(testScheduler))
        val gate = CompletableDeferred<Unit>()
        val reported = CompletableDeferred<AnkiOutcome>()
        val viewModel = viewModel(
            addCardDeferred = { word, marks, _ ->
                gate.await()
                marks[word.id] = 42L
                AnkiResult.Added(42L)
            },
            reportAway = { reported.complete(it) },
            longRunning = scope,
        )

        viewModel.addAllToAnki()
        store.clear()
        gate.complete(Unit)

        assertEquals(AnkiOutcome.Many(added = 1), reported.await())
        scope.cancel()
    }

    @Test
    fun changesToManyWordsAreSavedTogetherOrNotAtAll() = runTest {
        listOf("猫", "犬").forEach { repository.record(lookedUp(it)) }
        val ids = repository.all.first().map { it.id }
        runCatching {
            repository.together {
                repository.markLearned(ids[0])
                repository.delete(ids[1])
                error("stopped half way")
            }
        }
        val after = repository.all.first()
        assertEquals(ids.toSet(), after.map { it.id }.toSet())
        assertTrue(after.none { it.status == WordStatus.LEARNED })
    }
}
