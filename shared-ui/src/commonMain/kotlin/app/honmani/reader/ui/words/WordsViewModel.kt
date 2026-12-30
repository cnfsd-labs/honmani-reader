package app.honmani.reader.ui.words

import java.io.File
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.honmani.reader.anki.AnkiCheck
import app.honmani.reader.anki.AnkiResult
import app.honmani.reader.anki.VoiceProblem
import app.honmani.reader.audio.UiSound
import app.honmani.reader.data.export.CsvExports
import app.honmani.reader.data.review.ReviewCardEntity
import app.honmani.reader.data.review.ReviewRules
import app.honmani.reader.data.review.ReviewState
import app.honmani.reader.data.settings.AppearanceSettings
import app.honmani.reader.data.words.DeletedWord
import app.honmani.reader.data.words.SessionWords
import app.honmani.reader.data.words.WordEntity
import app.honmani.reader.data.words.WordKnowledge
import app.honmani.reader.data.words.WordLookupEntity
import app.honmani.reader.data.words.WordRepository
import app.honmani.reader.data.words.WordScheduler
import app.honmani.reader.data.words.WordStep
import app.honmani.reader.diagnostics.logWarning
import app.honmani.reader.lookup.Frequency
import app.honmani.reader.lookup.LookupGroup
import app.honmani.reader.lookup.LookupGroups
import app.honmani.reader.lookup.metaKey
import app.honmani.reader.sharedui.platform.HonmaniContainer
import app.honmani.reader.sharedui.platform.Messages
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class WordFilter {
    /** Saved words not known yet, starred first, then the most looked up (recently). */
    LEARNING,

    /** Words known: read often enough without a lookup, or marked as learned. */
    KNOWN,
}

data class WordsUiState(
    /** The list shown, the one exports take. */
    val filter: WordFilter = WordFilter.LEARNING,
    /** The saved words of each list; null until loaded. */
    val learning: List<WordEntity>? = null,
    val known: List<WordEntity>? = null,
    /** In the known list, after the saved words: words known from reading alone, with how often each was read. */
    val knownByReading: List<Pair<String, Int>> = emptyList(),
    /** Progress of saved words in steps of `WordProgress.KNOWN`, by id. */
    val steps: Map<Long, Int> = emptyMap(),
    /** Memory of the words in review, 0 to 1 (1: known by memory), by id; together with [steps] in `WordProgress.shown`. */
    val memory: Map<Long, Float> = emptyMap(),
    /** The review card of each word that has one, by word id. */
    val cards: Map<Long, ReviewCardEntity> = emptyMap(),
    val knownCount: Int = 0,
    /** Words in the learning list without an Anki card, for "Add all to Anki" (grammar words it left out not counted). */
    val notInAnki: Int = 0,
    /** Words in the learning list that are Anki's to review without a card known here (after a restore): nobody asks them. */
    val waitingForAnki: List<Long> = emptyList(),
    /** The word whose details are shown, if any. */
    val expanded: Long? = null,
    /** The expanded word's latest lookups, newest first. */
    val lookups: List<WordLookupEntity> = emptyList(),
    /** The word known from reading alone whose meaning is shown, if any. */
    val readWord: ReadWordDetails? = null,
    /** Words added so far and how many in all, while "Add all" or a package for Anki runs. */
    val ankiProgress: Pair<Int, Int>? = null,
    /** The progress is that of an Anki package being saved, not of "Add all". */
    val savingPackage: Boolean = false,
    /** "Check against Anki" is running. */
    val checkingAnki: Boolean = false,
    /** Words whose card is being made right now. */
    val addingToAnki: Set<Long> = emptySet(),
    /** How common each word of the shown list is (first frequency dictionary), by id; empty if switched off. */
    val frequencies: Map<Long, Frequency> = emptyMap(),
    /** The words of the latest reading session, for the sheet "Words from this session". */
    val session: SessionWords = SessionWords(null, emptyList()),
    /** The search text for the lists ([filterWords]); empty shows all. */
    val query: String = "",
    /** The book the lists are narrowed to (words looked up in it); null shows all. */
    val book: WordsBook? = null,
    /** Ids of the words looked up in [book]; null without a book or until loaded. */
    val bookWords: Set<Long>? = null,
    /** Ids of the books with at least one lookup, the ones the book filter offers. */
    val lookedUpBooks: Set<Long> = emptySet(),
    /** The words picked for a bulk action (a long press starts picking); empty when nothing is picked. */
    val selected: Set<Long> = emptySet(),
    /** The order the reader chose for each list; a list not in it uses [WordSort.default]. */
    val sorts: Map<WordFilter, WordSort> = emptyMap(),
) {
    fun sortOf(filter: WordFilter): WordSort = sorts[filter] ?: WordSort.default(filter)
}

/** A book the Words lists are narrowed to. */
data class WordsBook(val id: Long, val title: String)

/** How adding to Anki went: one word, or several from "Add all". */
sealed interface AnkiOutcome {
    data class One(val expression: String, val result: AnkiResult) : AnkiOutcome

    /**
     * "Add all" finished: [added] new cards; [stopped] is the result that ended it early,
     * [audioProblem] why some cards went in without audio, if so, and [leftOut] how many
     * grammar words (の, です) were passed over.
     */
    data class Many(
        val added: Int,
        val stopped: AnkiResult? = null,
        val audioProblem: VoiceProblem? = null,
        val leftOut: Int = 0,
    ) : AnkiOutcome

    /**
     * [count] words were written to a file for Anki's import: a package with audio if
     * [packaged] ([audioProblem]: why some cards have none), else a text file.
     */
    data class Exported(val count: Int, val packaged: Boolean = false, val audioProblem: VoiceProblem? = null) :
        AnkiOutcome

    /** [count] words were written to a CSV file. */
    data class CsvExported(val count: Int) : AnkiOutcome

    /** So many words left waiting by Anki are reviewed in Honmani now. */
    data class ReviewedHere(val count: Int) : AnkiOutcome

    data object ExportFailed : AnkiOutcome

    /** "Check against Anki" finished. */
    data class Checked(val result: AnkiCheck) : AnkiOutcome
}

/** A change the user can undo from a snackbar. */
sealed interface WordChange {
    /** [progress]: the word's reading progress before, which Undo puts back (null: none yet). */
    data class Learned(val id: Long, val expression: String, val progress: WordStep? = null) : WordChange

    data class Ignored(val id: Long, val expression: String) : WordChange

    data class Deleted(val deleted: DeletedWord) : WordChange {
        val expression: String get() = deleted.word.expression
    }

    /** The words of a selection moved to Known; [progress] as in [Learned], by word id. */
    data class LearnedMany(val ids: List<Long>, val progress: Map<Long, WordStep> = emptyMap()) : WordChange

    /** The words of a selection moved back to Learning. */
    data class LearningMany(val ids: List<Long>) : WordChange

    data class IgnoredMany(val ids: List<Long>) : WordChange

    /** Words of a selection taken out of the reviews. */
    data class NotReviewedMany(val ids: List<Long>) : WordChange

    /** Words of a selection asked on a chosen day, or ([startedOver]) like new ones again; [cards]: as they were. */
    data class Rescheduled(val cards: List<ReviewCardEntity>, val startedOver: Boolean) : WordChange

    data class StarredMany(val ids: List<Long>) : WordChange

    data class DeletedMany(val deleted: List<DeletedWord>) : WordChange
}

@OptIn(ExperimentalCoroutinesApi::class)
class WordsViewModel(
    private val repository: WordRepository,
    /** Adds a word to Anki with the sentence of a lookup (null: the latest). */
    private val addCard: suspend (WordEntity, WordLookupEntity?) -> AnkiResult = { _, _ -> AnkiResult.Refused },
    /**
     * Like [addCard], but puts the "in Anki" mark (word id to note id) in the map instead of writing it;
     * the Boolean says whether the voice is asked.
     */
    private val addCardDeferred: suspend (WordEntity, MutableMap<Long, Long>, Boolean) -> AnkiResult = { word, _, _ -> addCard(word, null) },
    /** Writes many "in Anki" marks (word id to note id) at once. */
    private val markInAnki: suspend (Map<Long, Long>) -> Unit = {},
    /** Where "Add all to Anki" runs, so it goes on if the screen is left; null: with the screen. */
    private val longRunning: CoroutineScope? = null,
    /** The words as a text file for Anki's import. */
    private val ankiText: suspend (List<WordEntity>) -> String = { "" },
    /** Writes text to a document the reader picked (a content URI). */
    private val writeDocument: suspend (uri: String, text: String) -> Unit = { _, _ -> },
    /**
     * Writes the words as an Anki package with audio to a document the reader picked, telling
     * how many are done; returns why cards have no audio, if so.
     */
    private val writePackage: suspend (uri: String, List<WordEntity>, onProgress: (Int) -> Unit) -> VoiceProblem? =
        { _, _, _ -> null },
    /** Deletes a document the reader picked (a package that failed half way); failures are swallowed. */
    private val deleteDocument: suspend (uri: String) -> Unit = {},
    /** Tells the result of a bulk Anki action or package export that finished after the screen was left. */
    private val reportAway: (AnkiOutcome) -> Unit = {},
    /** Compares the "in Anki" marks with AnkiDroid's notes. */
    private val checkAnki: suspend () -> AnkiCheck = { AnkiCheck.NotInstalled },
    /** What was read and how well each word is known; null while it is worked out. */
    private val knowledge: Flow<WordKnowledge?> = flowOf(null),
    /** Memory of the words in review (see [WordsUiState.memory]). */
    private val memory: Flow<Map<Long, Float>> = flowOf(emptyMap()),
    /** The review cards there are. */
    cards: Flow<List<ReviewCardEntity>> = flowOf(emptyList()),
    /** Takes a word back into the reviews ("Don't review" undone). */
    private val reviewAgain: suspend (Long) -> Unit = {},
    /** Takes words out of the reviews; those it changed. */
    private val dontReview: suspend (Collection<Long>) -> List<Long> = { it.toList() },
    /** Has words asked again on a day; null: they start over. The cards as they were. */
    private val reschedule: suspend (Collection<Long>, LocalDate?) -> List<ReviewCardEntity> = { _, _ -> emptyList() },
    private val restoreCard: suspend (ReviewCardEntity) -> Unit = {},
    /** Looks a word up in the dictionaries, as a tap in a book would. */
    private val lookUp: suspend (String) -> List<LookupGroup> = { emptyList() },
    /** Whether the list shows how common each word is (a setting). */
    private val showFrequency: Flow<Boolean> = flowOf(false),
    /** How common each word is, by [app.honmani.reader.lookup.metaKey] of its form and reading; one batch for all. */
    private val frequencyOf: suspend (List<Pair<String, String>>) -> Map<String, Frequency> = { emptyMap() },
    /** The words of the latest reading session. */
    private val session: Flow<SessionWords> = flowOf(SessionWords(null, emptyList())),
    /** The time zone the CSV export writes times in. */
    private val zone: () -> ZoneId = ZoneId::systemDefault,
    /** Ids of the books in the library; null: not known (keeps any chosen book). */
    private val libraryBookIds: Flow<Set<Long>?> = flowOf(null),
    /** The orders the reader chose before (a setting); a list not in it starts with [WordSort.default]. */
    savedSorts: Map<WordFilter, WordSort> = emptyMap(),
    /** Keeps a chosen order for the next start. */
    private val saveSort: (WordFilter, WordSort) -> Unit = { _, _ -> },
    /** The stored reading progress of the words with these ids. */
    private val progressOf: suspend (Collection<Long>) -> Map<Long, WordStep> = { emptyMap() },
    /** Puts the stored reading progress back as it was (null: none), for an Undo of "Mark as learned". */
    private val revertProgress: suspend (Map<Long, WordStep?>) -> Unit = {},
    /** Where the lists are worked out; tests run it in place. */
    private val work: CoroutineContext = Dispatchers.Default,
) : ViewModel() {
    private val cardsById: Flow<Map<Long, ReviewCardEntity>> = cards.map { list -> list.associateBy { it.wordId } }
    private val filter = MutableStateFlow(WordFilter.LEARNING)
    private val expanded = MutableStateFlow<Long?>(null)
    private val query = MutableStateFlow("")
    private val book = MutableStateFlow<WordsBook?>(null)
    private val selection = MutableStateFlow<Set<Long>>(emptySet())
    private val sorts = MutableStateFlow(savedSorts)
    /** The chosen book with its words, together so a new choice never shows the old book's words. */
    private val bookWords: Flow<Pair<WordsBook?, Set<Long>?>> = combine(book, libraryBookIds) { chosen, ids ->
        // A book removed from the library drops out of the filter (its chip would stay with no way back).
        if (chosen != null && ids != null && chosen.id !in ids) {
            book.compareAndSet(chosen, null)
            null
        } else {
            chosen
        }
    }.distinctUntilChanged().flatMapLatest { chosen ->
        if (chosen == null) flowOf(null to null) else repository.bookWordIds(chosen.id).map { chosen to it }
    }
    private val _changes = Channel<WordChange>(Channel.BUFFERED)
    private val _ankiOutcomes = Channel<AnkiOutcome>(Channel.BUFFERED)

    /** Set once the screen is gone; results of work that outlives it go to [reportAway]. */
    @Volatile
    private var cleared = false

    override fun onCleared() {
        cleared = true
    }
    private val ankiProgress = MutableStateFlow<Pair<Int, Int>?>(null)
    private val savingPackage = MutableStateFlow(false)
    private val addingToAnki = MutableStateFlow<Set<Long>>(emptySet())
    private val checkingAnki = MutableStateFlow(false)

    /** Grammar words "Add all" passed over, so it neither counts nor checks them again. */
    private val grammarWords = MutableStateFlow<Set<Long>>(emptySet())
    private val readWord = MutableStateFlow<ReadWordDetails?>(null)
    private var readWordJob: Job? = null

    /** Results of adding to Anki, to tell the reader. */
    val ankiOutcomes: Flow<AnkiOutcome> = _ankiOutcomes.receiveAsFlow()

    /** Changes to offer an undo for. */
    val changes: Flow<WordChange> = _changes.receiveAsFlow()

    /** The change whose undo is on screen, kept here so leaving the tab doesn't drop its undo. */
    var shownChange: WordChange? = null

    private val lists: Flow<WordLists> = combine(repository.all, knowledge.onStart { emit(null) }) { words, knowledge ->
        WordLists.of(words, knowledge)
    }.flowOn(work)

    private val words: Flow<List<WordEntity>> = combine(filter, lists) { filter, lists ->
        if (filter == WordFilter.LEARNING) lists.learning else lists.known
    }

    private val lookups: Flow<List<WordLookupEntity>> = expanded.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else repository.lookups(id)
    }

    /** Looked up again only when the words shown change, not on every lookup count. */
    private val frequencies: Flow<Map<Long, Frequency>> = showFrequency.flatMapLatest { on ->
        if (!on) {
            flowOf(emptyMap())
        } else {
            words.map { list -> list.map { Triple(it.id, it.expression, it.reading) }.toSet() }
                .distinctUntilChanged()
                .mapLatest { shown ->
                    val found = try {
                        frequencyOf(shown.map { (_, expression, reading) -> expression to reading })
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        logWarning("Honmani.words", "Frequency lookup failed", e)
                        emptyMap()
                    }
                    shown.mapNotNull { (id, expression, reading) ->
                        found[metaKey(expression, reading)]?.let { id to it }
                    }.toMap()
                }
        }
    }

    val uiState: StateFlow<WordsUiState> =
        combine(filter, lists, expanded, lookups) { filter, lists, expanded, lookups ->
            WordsUiState(
                filter = filter,
                learning = lists.learning,
                known = lists.known,
                knownByReading = lists.knownByReading,
                steps = lists.steps,
                knownCount = lists.knownCount,
                notInAnki = lists.learning.count { it.ankiNoteId == null },
                waitingForAnki = lists.learning.filter { it.scheduler == WordScheduler.ANKI && it.ankiNoteId == null }.map { it.id },
                expanded = expanded,
                lookups = if (expanded == null) emptyList() else lookups,
            )
        }.combine(ankiProgress) { state, progress -> state.copy(ankiProgress = progress) }
            .combine(addingToAnki) { state, adding -> state.copy(addingToAnki = adding) }
            .combine(savingPackage) { state, saving -> state.copy(savingPackage = saving) }
            .combine(checkingAnki) { state, checking -> state.copy(checkingAnki = checking) }
            .combine(readWord) { state, word -> state.copy(readWord = word) }
            .combine(memory.onStart { emit(emptyMap()) }) { state, memory -> state.copy(memory = memory) }
            .combine(cardsById.onStart { emit(emptyMap()) }) { state, cards -> state.copy(cards = cards) }
            .combine(frequencies.onStart { emit(emptyMap()) }) { state, found -> state.copy(frequencies = found) }
            .combine(session) { state, session -> state.copy(session = session) }
            .combine(query) { state, query -> state.copy(query = query) }
            .combine(bookWords) { state, (book, words) -> state.copy(book = book, bookWords = words) }
            .combine(repository.lookedUpBookIds.onStart { emit(emptySet()) }) { state, books -> state.copy(lookedUpBooks = books) }
            .combine(selection) { state, selected -> state.copy(selected = selected) }
            .combine(sorts) { state, sorts -> state.copy(sorts = sorts) }
            .combine(grammarWords) { state, grammar ->
                state.copy(notInAnki = state.learning.orEmpty().count { it.ankiNoteId == null && it.id !in grammar })
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WordsUiState(sorts = savedSorts))

    fun setQuery(value: String) {
        query.value = value
        // What is picked must stay what the list shows: a bulk action never reaches a word out of sight.
        selection.value = emptySet()
    }

    /** Shows only the words looked up in [value]; null shows all. */
    fun setBook(value: WordsBook?) {
        book.value = value
        selection.value = emptySet()
    }

    fun setFilter(value: WordFilter) {
        if (filter.value == value) return
        filter.value = value
        expanded.value = null
        selection.value = emptySet()
        closeReadWord()
    }

    /** Orders the list [filter] by [sort]. */
    fun setSort(filter: WordFilter, sort: WordSort) {
        sorts.update { it + (filter to sort) }
        saveSort(filter, sort)
    }

    /** Picks or unpicks a word for a bulk action; a picked word's details close. */
    fun toggleSelected(id: Long) {
        expanded.value = null
        closeReadWord()
        selection.update { if (id in it) it - id else it + id }
    }

    /** Picks exactly [ids]. */
    fun selectAll(ids: Collection<Long>) {
        selection.value = ids.toSet()
    }

    fun clearSelection() {
        selection.value = emptySet()
    }

    /** Moves the picked words [ids] to Known. */
    fun markLearnedMany(ids: Collection<Long>) = bulk(ids) { list ->
        val before = progressOf(list)
        repository.together { list.forEach { repository.markLearned(it) } }
        _sounds.tryEmit(UiSound.CONFIRM)
        WordChange.LearnedMany(list, before)
    }

    /** Moves the picked words [ids] back to Learning. */
    fun markLearningMany(ids: Collection<Long>) = bulk(ids) { list ->
        repository.together { list.forEach { repository.markLearning(it) } }
        WordChange.LearningMany(list)
    }

    fun ignoreMany(ids: Collection<Long>) = bulk(ids) { list ->
        repository.together { list.forEach { repository.setIgnored(it, true) } }
        WordChange.IgnoredMany(list)
    }

    /** Takes the picked words [ids] out of the reviews ("Don't review"). */
    fun dontReviewMany(ids: Collection<Long>) = bulk(ids) { list -> dontReview(list).takeIf { it.isNotEmpty() }?.let(WordChange::NotReviewedMany) }

    /** Asks the words again on [day]; null: they start over as new ones. */
    fun rescheduleMany(ids: Collection<Long>, day: LocalDate?) =
        bulk(ids) { list -> reschedule(list, day).takeIf { it.isNotEmpty() }?.let { WordChange.Rescheduled(it, startedOver = day == null) } }

    fun starMany(ids: Collection<Long>) = bulk(ids) { list ->
        repository.together { list.forEach { repository.setStarred(it, true) } }
        WordChange.StarredMany(list)
    }

    fun deleteMany(ids: Collection<Long>) = bulk(ids) { list ->
        val removed = repository.together { list.mapNotNull { repository.delete(it) } }
        if (removed.isEmpty()) null else WordChange.DeletedMany(removed)
    }

    /** Ends the picking, runs [action] on [ids] and offers the change it returns (null: nothing) to undo. */
    private fun bulk(ids: Collection<Long>, action: suspend (List<Long>) -> WordChange?) {
        val list = ids.distinct()
        selection.value = emptySet()
        if (list.isEmpty()) return
        viewModelScope.launch {
            action(list)?.let { _changes.send(it) }
        }
    }

    /** Shows or hides the details of a word. */
    fun toggleExpanded(id: Long) {
        expanded.value = if (expanded.value == id) null else id
        closeReadWord()
    }

    /** Hides the details that are open. */
    fun collapse() {
        expanded.value = null
        closeReadWord()
    }

    /**
     * Shows or hides the meaning of [expression], a word known from reading alone: it was never
     * looked up, so the dictionaries are asked now.
     */
    fun toggleReadWord(expression: String) {
        val open = readWord.value?.expression == expression
        closeReadWord()
        if (open) return
        expanded.value = null
        readWord.value = ReadWordDetails(expression)
        readWordJob = viewModelScope.launch {
            val entry = try {
                ReadWordDetails.entryFor(expression, withContext(Dispatchers.Default) { lookUp(expression) })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // No meaning to show is all a failed lookup means here.
                null
            }
            readWord.value = ReadWordDetails(expression, loading = false, entry = entry)
        }
    }

    private fun closeReadWord() {
        readWordJob?.cancel()
        readWord.value = null
    }

    private val _sounds = MutableSharedFlow<UiSound>(extraBufferCapacity = 1)

    /** Soft sound cues emitted on confirmed word-list actions. */
    val sounds: SharedFlow<UiSound> = _sounds.asSharedFlow()

    fun setStarred(id: Long, starred: Boolean) {
        viewModelScope.launch {
            repository.setStarred(id, starred)
            if (starred) _sounds.tryEmit(UiSound.CONFIRM)
        }
    }

    fun markLearned(word: WordEntity) {
        viewModelScope.launch {
            val before = progressOf(listOf(word.id))[word.id]
            repository.markLearned(word.id)
            _sounds.tryEmit(UiSound.CONFIRM)
            _changes.send(WordChange.Learned(word.id, word.expression, before))
        }
    }

    /** The ignored words, for the sheet "Ignored words". */
    val ignoredWords: StateFlow<List<WordEntity>> = repository.ignored
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** The words taken out of the reviews ("Don't review"), for the same sheet. */
    val pausedWords: StateFlow<List<WordEntity>> = combine(repository.all, cardsById) { words, cards ->
        words.filter { !it.ignored && cards[it.id]?.state == ReviewState.SUSPENDED }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun resumeReviews(id: Long) {
        viewModelScope.launch { reviewAgain(id) }
    }

    fun ignore(word: WordEntity) {
        viewModelScope.launch {
            repository.setIgnored(word.id, true)
            _changes.send(WordChange.Ignored(word.id, word.expression))
        }
    }

    fun unignore(id: Long) {
        viewModelScope.launch { repository.setIgnored(id, false) }
    }

    fun markLearning(id: Long) {
        viewModelScope.launch { repository.markLearning(id) }
    }

    fun delete(id: Long) {
        viewModelScope.launch {
            repository.delete(id)?.let { _changes.send(WordChange.Deleted(it)) }
        }
    }

    /** Adds [word] to Anki, with the sentence of [lookup] if given. */
    fun addToAnki(word: WordEntity, lookup: WordLookupEntity? = null) {
        if (word.id in addingToAnki.value) return
        addingToAnki.update { it + word.id }
        viewModelScope.launch {
            try {
                val result = addCard(word, lookup)
                if (result is AnkiResult.Added) _sounds.tryEmit(UiSound.CONFIRM)
                _ankiOutcomes.send(AnkiOutcome.One(word.expression, result))
            } finally {
                addingToAnki.update { it - word.id }
            }
        }
    }

    /**
     * Adds every word being learned that has no card to Anki, one after another, except grammar
     * words (の, です: [LookupGroups.isGrammarWord]); stops if AnkiDroid can't take them. A
     * single word's button still adds a grammar word.
     */
    fun addAllToAnki() {
        if (ankiProgress.value != null) return
        // Set now, not after the list is read, so a second tap can't start a second run.
        ankiProgress.value = 0 to 1
        (longRunning ?: viewModelScope).launch {
            var added = 0
            var leftOut = 0
            var stopped: AnkiResult? = null
            var audioProblem: VoiceProblem? = null
            // The marks are written in chunks, not one by one: each write makes the lists re-read.
            val marks = LinkedHashMap<Long, Long>()
            suspend fun flushMarks() {
                if (marks.isEmpty()) return
                val batch = LinkedHashMap(marks)
                marks.clear()
                withContext(NonCancellable) { markInAnki(batch) }
            }
            try {
                val suggested = lists.first().learning.filter { it.ankiNoteId == null && it.id !in grammarWords.value }
                for ((i, word) in suggested.withIndex()) {
                    ankiProgress.value = i to suggested.size
                    if (marks.size >= MARK_CHUNK) flushMarks()
                    if (isGrammarWord(word)) {
                        grammarWords.update { it + word.id }
                        leftOut++
                        continue
                    }
                    // A voice that failed once (no key, offline, no Japanese) is not asked again for every card.
                    when (val result = addCardDeferred(word, marks, audioProblem == null)) {
                        is AnkiResult.Added -> {
                            added++
                            audioProblem = audioProblem ?: result.audioProblem
                        }
                        AnkiResult.AlreadyInAnki -> Unit
                        else -> {
                            stopped = result
                            break
                        }
                    }
                }
            } finally {
                flushMarks()
                ankiProgress.value = null
            }
            val outcome = AnkiOutcome.Many(added, stopped, audioProblem, leftOut)
            if (cleared) reportAway(outcome) else _ankiOutcomes.send(outcome)
        }
    }

    private suspend fun isGrammarWord(word: WordEntity): Boolean = try {
        withContext(Dispatchers.Default) { lookUp(word.expression) }
            .firstOrNull { it.expression == word.expression && it.reading == word.reading }
            ?.let(LookupGroups::isGrammarWord) == true
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logWarning("Honmani.words", "Grammar word check failed", e)
        false
    }

    /** Compares the "in Anki" marks with AnkiDroid: forgets cards deleted there, marks cards found. */
    fun checkAgainstAnki() {
        if (checkingAnki.value) return
        checkingAnki.value = true
        viewModelScope.launch {
            try {
                _ankiOutcomes.send(AnkiOutcome.Checked(checkAnki()))
            } finally {
                checkingAnki.value = false
            }
        }
    }

    /** Words Anki no longer asks here are asked by Honmani. */
    fun reviewHere() {
        val waiting = uiState.value?.waitingForAnki.orEmpty()
        viewModelScope.launch { _ankiOutcomes.send(AnkiOutcome.ReviewedHere(repository.reviewHere(waiting))) }
    }

    /** Writes the words of the current list to [uri] as a file for Anki's import. */
    fun exportToFile(uri: String) {
        viewModelScope.launch {
            val outcome = try {
                val list = words.first()
                writeDocument(uri, ankiText(list))
                AnkiOutcome.Exported(list.size)
            } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                throw e
            } catch (e: Exception) {
                logWarning("Honmani.words", "Anki text export failed", e)
                AnkiOutcome.ExportFailed
            }
            _ankiOutcomes.send(outcome)
        }
    }

    /** Writes every saved word, with its lookup history, to [uri] as a CSV file. */
    fun exportCsv(uri: String) {
        viewModelScope.launch {
            val outcome = try {
                val list = repository.all.first()
                writeDocument(uri, CsvExports.words(list, zone()))
                AnkiOutcome.CsvExported(list.size)
            } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                throw e
            } catch (e: Exception) {
                logWarning("Honmani.words", "CSV export failed", e)
                AnkiOutcome.ExportFailed
            }
            _ankiOutcomes.send(outcome)
        }
    }

    /** Writes the words of the current list to [uri] as an Anki package with audio; [lookedUp]: only those looked up, not a deck's. */
    fun exportPackage(uri: String, lookedUp: Boolean = false) {
        if (ankiProgress.value != null) return
        savingPackage.value = true
        ankiProgress.value = 0 to 1
        // Not with the screen: leaving it half way would leave an empty file and no word on it.
        (longRunning ?: viewModelScope).launch {
            var written = false
            val outcome = try {
                val list = words.first().filter { !lookedUp || it.lookupCount > 0 }
                ankiProgress.value = 0 to list.size
                val problem = writePackage(uri, list) { done ->
                    ankiProgress.value = done.coerceAtMost(list.size - 1) to list.size
                }
                written = true
                AnkiOutcome.Exported(list.size, packaged = true, audioProblem = problem)
            } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                throw e
            } catch (e: Exception) {
                logWarning("Honmani.words", "Anki package export failed", e)
                AnkiOutcome.ExportFailed
            } finally {
                // A failed or stopped export leaves no empty or broken file behind.
                if (!written) withContext(NonCancellable) { deleteDocument(uri) }
                ankiProgress.value = null
                savingPackage.value = false
            }
            if (cleared) reportAway(outcome) else _ankiOutcomes.send(outcome)
        }
    }

    fun undo(change: WordChange) {
        viewModelScope.launch {
            when (change) {
                // Back to Learning, and to the progress it had: moving a word back by hand would
                // leave it one lookup short of known instead.
                is WordChange.Learned -> {
                    repository.markLearning(change.id)
                    revertProgress(mapOf(change.id to change.progress))
                }
                is WordChange.Ignored -> repository.setIgnored(change.id, false)
                is WordChange.Deleted -> repository.restore(change.deleted)
                is WordChange.LearnedMany -> {
                    repository.together { change.ids.forEach { repository.markLearning(it) } }
                    revertProgress(change.ids.associateWith { change.progress[it] })
                }
                is WordChange.LearningMany -> repository.together { change.ids.forEach { repository.markLearned(it) } }
                is WordChange.IgnoredMany -> repository.together { change.ids.forEach { repository.setIgnored(it, false) } }
                is WordChange.NotReviewedMany -> repository.together { change.ids.forEach { reviewAgain(it) } }
                is WordChange.Rescheduled -> repository.together { change.cards.forEach { restoreCard(it) } }
                is WordChange.StarredMany -> repository.together { change.ids.forEach { repository.setStarred(it, false) } }
                is WordChange.DeletedMany -> repository.together { change.deleted.forEach { repository.restore(it) } }
            }
        }
    }

    companion object {
        /** Cards added between writes of their "in Anki" marks. */
        private const val MARK_CHUNK = 50

        fun factory(container: HonmaniContainer) = viewModelFactory {
            initializer {
                WordsViewModel(
                    repository = container.wordRepository,
                    addCard = { word, lookup -> container.ankiExporter.add(word, lookup) },
                    addCardDeferred = { word, marks, speak -> container.ankiExporter.add(word, null, marks, speak) },
                    markInAnki = { container.wordRepository.setAnkiNotes(it) },
                    longRunning = container.applicationScope,
                    ankiText = { list -> container.ankiExporter.textFile(list) },
                    checkAnki = { container.ankiSync.check() },
                    writeDocument = { uri, text ->
                        withContext(Dispatchers.IO) {
                            val out = container.openOutput(uri)
                                ?: throw IOException("Cannot write $uri")
                            out.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                        }
                    },
                    writePackage = { uri, list, onProgress ->
                        // Made apart and copied when it is complete: opening empties a file the reader picked to overwrite.
                        val made = File(container.cacheDir, "words-export.apkg")
                        try {
                            val problem = withContext(Dispatchers.IO) { made.outputStream() }.use { container.ankiExporter.ankiPackage(list, it, onProgress) }
                            withContext(Dispatchers.IO) {
                                val out = container.openOutput(uri) ?: throw IOException("Cannot write $uri")
                                out.use { to -> made.inputStream().use { it.copyTo(to) } }
                            }
                            problem
                        } finally {
                            made.delete()
                        }
                    },
                    deleteDocument = { uri -> withContext(Dispatchers.IO) { container.deleteOutput(uri) } },
                    reportAway = { outcome -> showAwayOutcome(Messages(container), outcome) },
                    knowledge = container.wordKnowledge,
                    memory = combine(container.reviewRepository.observeCards(), container.reviewSettings.knownAfterDays) { cards, knownAfter ->
                        cards.filter { it.state == ReviewState.REVIEW }.associate { it.wordId to ReviewRules.memory(it, knownAfter) }
                    },
                    cards = container.reviewRepository.observeCards(),
                    reviewAgain = container.reviewRepository::unsuspend,
                    dontReview = container.reviewRepository::suspendAll,
                    reschedule = { ids, day -> container.reviewRepository.run { if (day == null) startOver(ids) else askOn(ids, day) } },
                    restoreCard = container.reviewRepository::restore,
                    lookUp = { word -> LookupGroups.from(container.dictionaryLookup.lookup(word, emptyList())) },
                    showFrequency = container.appearanceSettings.showWordFrequency,
                    frequencyOf = { words -> container.dictionaryLookup.frequencies(words) },
                    session = container.wordRepository.session,
                    libraryBookIds = container.bookDao.observeAll().map { books -> books.mapTo(HashSet()) { it.id } },
                    savedSorts = WordFilter.entries.mapNotNull { filter ->
                        WordSort.stored(filter, container.appearanceSettings.wordsSort(sortKey(filter)))?.let { filter to it }
                    }.toMap(),
                    saveSort = { filter, sort -> container.appearanceSettings.setWordsSort(sortKey(filter), sort.name) },
                    progressOf = { ids ->
                        withContext(Dispatchers.IO) { container.wordProgressStore.load().filterKeys { it in ids } }
                    },
                    revertProgress = { steps ->
                        withContext(Dispatchers.IO) { steps.forEach { (id, step) -> container.wordProgressStore.revert(id, step) } }
                    },
                )
            }
        }

        /** The setting that keeps the order of the list [filter]. */
        private fun sortKey(filter: WordFilter) = when (filter) {
            WordFilter.LEARNING -> AppearanceSettings.KEY_WORDS_SORT_LEARNING
            WordFilter.KNOWN -> AppearanceSettings.KEY_WORDS_SORT_KNOWN
        }
    }
}
