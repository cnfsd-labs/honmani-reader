package app.honmani.reader.ui.reader

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.honmani.reader.anki.AnkiResult
import app.honmani.reader.anki.CardContent
import app.honmani.reader.anki.VoiceProblem
import app.honmani.reader.anki.cardGlossary
import app.honmani.reader.audio.UiSound
import app.honmani.reader.data.dictionary.FailureReason
import app.honmani.reader.data.review.PanelReviewUndo
import app.honmani.reader.data.words.DeletedWord
import app.honmani.reader.data.words.LookedUpWord
import app.honmani.reader.data.words.LookupOrigin
import app.honmani.reader.data.words.LookupUndo
import app.honmani.reader.data.words.WordRepository
import app.honmani.reader.data.words.WordStatus
import app.honmani.reader.lookup.FuriganaOverride
import app.honmani.reader.lookup.KanjiInfo
import app.honmani.reader.lookup.LookupGroup
import app.honmani.reader.lookup.LookupGroups
import app.honmani.reader.lookup.LookupResult
import app.honmani.reader.lookup.RubySpan
import app.honmani.reader.lookup.SentenceContext
import app.honmani.reader.sharedui.platform.HonmaniContainer
import app.honmani.reader.ui.theme.Haptic
import java.io.File
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the lookup panel shows; null when it is closed. */
sealed interface LookupPanelState {
    val tap: TapLookup

    data class Results(
        override val tap: TapLookup,
        val groups: List<LookupGroup>,
        /** Characters of the tapped text covered by the best match, to mark in the book. */
        val highlight: Highlight,
        /** Words already in Anki, as [WordRepository.key]s. */
        val inAnki: Set<String> = emptySet(),
        /** Words starred in the word list, as [WordRepository.key]s. */
        val starred: Set<String> = emptySet(),
        /** Words ignored ("Ignore word"), as [WordRepository.key]s. */
        val ignored: Set<String> = emptySet(),
        /** Saved words that are known (status learned), as [WordRepository.key]s. */
        val learned: Set<String> = emptySet(),
        /** The furigana corrections of saved words ([app.honmani.reader.lookup.FuriganaOverride]), by [WordRepository.key]. */
        val furigana: Map<String, String> = emptyMap(),
        /** Words in the word list, as [WordRepository.key]s; only a panel that saves nothing by itself asks (a search, a review). */
        val saved: Set<String> = emptySet(),
        /** Words whose card is being made right now, as [WordRepository.key]s. */
        val addingToAnki: Set<String> = emptySet(),
        /** The results this word was reached from by tapping a reference; null for a tap in the book. */
        val previous: Results? = null,
        /** What the kanji dictionaries say about the kanji in these words, by character. */
        val kanji: Map<String, KanjiInfo> = emptyMap(),
        /** The longest match the tap found, in characters of the tapped text: the most the match can grow to. */
        val longestMatch: Int = highlight.length,
        /** No match is shorter than this many characters (1 until a shorter lookup found nothing). */
        val shortestMatch: Int = 1,
        /** The tapped word ([WordRepository.key] of the first group) is due for review today: the panel offers Forgot / Got it. */
        val due: String? = null,
    ) : LookupPanelState {
        /** The match can be made one character shorter (only for a tap in the book, not a referenced word). */
        val canShorten: Boolean
            get() = previous == null && highlight.length > shortestMatch && MatchLength.shorter(tap.text, highlight.length) != null

        /** The match can be made one character longer. */
        val canLengthen: Boolean get() = previous == null && highlight.length < longestMatch
    }

    /** One kanji, opened from a word's results ([previous]) or tapped in the book alone. */
    data class Kanji(
        override val tap: TapLookup,
        val kanji: KanjiInfo,
        val previous: Results? = null,
        /** What stays marked in the book. */
        val highlight: Highlight? = previous?.highlight,
    ) : LookupPanelState

    data class NothingFound(override val tap: TapLookup) : LookupPanelState

    data class NoDictionaries(override val tap: TapLookup) : LookupPanelState
}

/** The tap in the book this panel began with, however many references were followed since. */
val LookupPanelState.firstTap: TapLookup
    get() {
        val before = when (this) {
            is LookupPanelState.Results -> previous
            is LookupPanelState.Kanji -> previous
            else -> null
        } ?: return tap
        return generateSequence(before) { it.previous }.last().tap
    }

/** The library book open in the reader. */
data class ReadingBook(val id: Long, val title: String)

class ReaderViewModel(
    private val lookup: suspend (text: String, ruby: List<RubySpan>) -> LookupResult,
    private val log: (String) -> Unit = {},
    /** Where in a sentence the word begins that the character at an index is inside ([WholeWord]); null: no such word. */
    private val wordStart: suspend (sentence: String, index: Int) -> Int? = { _, _ -> null },
    /** The reader's link to the library; see [TtuLibrary]. */
    val ttuLibrary: TtuLibrary = TtuLibrary(),
    /** Where the library keeps book files, which the reader WebView serves to ttu. */
    val booksDir: File = File("books"),
    /** Saves a lookup to the word list; returns what it changed, null if nothing. */
    private val recordLookup: suspend (LookedUpWord) -> LookupUndo? = { null },
    /** Takes back what [recordLookup] changed ("Don't save this lookup"). */
    private val undoLookup: suspend (LookupUndo) -> Unit = {},
    /** The library book that ttu holds under an id. */
    private val findBook: suspend (ttuId: Long) -> ReadingBook? = { null },
    /** Adds a card to Anki; see [app.honmani.reader.anki.AnkiExporter]. */
    private val addCard: suspend (CardContent) -> AnkiResult = { AnkiResult.Refused },
    /** Takes a card just added out of Anki again (expression, reading, note); see [app.honmani.reader.anki.AnkiExporter.takeBack]. */
    private val takeBackCard: suspend (String, String, Long) -> Boolean = { _, _, _ -> false },
    /** Which of these written forms are in Anki, as [WordRepository.key]s. */
    private val inAnki: suspend (Collection<String>) -> Set<String> = { emptySet() },
    /** Asks AnkiDroid itself for this word (expression, reading): also notes Honmani didn't make. */
    private val hasNote: suspend (expression: String, reading: String) -> Boolean = { _, _ -> false },
    /** Which of these words (expression, reading) are starred, as [WordRepository.key]s. */
    private val starredAmong: suspend (Collection<Pair<String, String>>) -> Set<String> = { emptySet() },
    /** Stars or unstars the saved word (expression, reading). */
    private val saveStar: suspend (expression: String, reading: String, starred: Boolean) -> Unit = { _, _, _ -> },
    /** Which of these words (expression, reading) are ignored, as [WordRepository.key]s. */
    private val ignoredAmong: suspend (Collection<Pair<String, String>>) -> Set<String> = { emptySet() },
    /** Ignores or un-ignores the saved word (expression, reading). */
    private val saveIgnored: suspend (expression: String, reading: String, ignored: Boolean) -> Unit = { _, _, _ -> },
    /** Which of these words (expression, reading) are known, as [WordRepository.key]s. */
    private val learnedAmong: suspend (Collection<Pair<String, String>>) -> Set<String> = { emptySet() },
    /** Moves the saved word (expression, reading) to Known, as "Mark as learned" in Words does. */
    private val saveLearned: suspend (expression: String, reading: String) -> Unit = { _, _ -> },
    /** Moves the saved word (expression, reading) back to Learning: the undo of [saveLearned]. */
    private val saveLearning: suspend (expression: String, reading: String) -> Unit = { _, _ -> },
    /**
     * Whether the saved word (expression, reading) is due for review today, judged by the card as
     * it was before the tap's own lookup (given) lapsed it; see [app.honmani.reader.data.review.PanelReview].
     */
    private val dueInReview: suspend (expression: String, reading: String, lookup: LookupUndo?) -> Boolean = { _, _, _ -> false },
    /** Grades the word from the panel (Got it or Forgot); null if it couldn't be. */
    private val gradeReview: suspend (expression: String, reading: String, gotIt: Boolean, lookup: LookupUndo?) -> PanelReviewUndo? =
        { _, _, _, _ -> null },
    /** Takes back a review [gradeReview] made. */
    private val undoReview: suspend (PanelReviewUndo) -> Unit = {},
    /** Deletes the saved word (expression, reading) as the word list does; null if it isn't saved. */
    private val deleteWord: suspend (expression: String, reading: String) -> DeletedWord? = { _, _ -> null },
    /** Puts back a word [deleteWord] removed (undo). */
    private val restoreWord: suspend (DeletedWord) -> Unit = {},
    /** The furigana corrections of these words (expression, reading) that have one, by [WordRepository.key]. */
    private val furiganaAmong: suspend (Collection<Pair<String, String>>) -> Map<String, String> = { emptyMap() },
    /** Keeps the meaning the reader chose for the saved word (expression, reading). */
    private val saveMeaning: suspend (expression: String, reading: String, meaning: String) -> Unit = { _, _, _ -> },
    /** Saves the furigana correction of the saved word (expression, reading); blank removes it. */
    private val saveFurigana: suspend (expression: String, reading: String, furigana: String) -> Unit = { _, _, _ -> },
    /** The kanji dictionaries' entries for the kanji in a text; see [app.honmani.reader.lookup.DictionaryLookup.kanji]. */
    private val lookupKanji: suspend (String) -> Map<String, KanjiInfo> = { emptyMap() },
    /** Says a word (as written, and its reading); returns why it couldn't. See [app.honmani.reader.anki.WordAudio]. */
    private val say: suspend (String, String) -> VoiceProblem? = { _, _ -> null },
    /** Reads a sentence aloud with the phone's voice; returns why it couldn't. See [app.honmani.reader.anki.WordAudio.playSentence]. */
    private val readAloud: suspend (String) -> VoiceProblem? = { null },
    /** Stops what [readAloud] or [say] is playing. */
    private val stopSpeaking: () -> Unit = {},
    /** Where lookups run and results become what the panel shows (parsing definitions), off the main thread. */
    private val compute: CoroutineDispatcher = Dispatchers.Default,
    /**
     * Where the lookups come from. A tap in a book ([LookupOrigin.READER]) saves its word; a
     * dictionary search ([LookupOrigin.SEARCH]) saves one only on "+ Learn", a star or an Anki card.
     */
    private val origin: LookupOrigin = LookupOrigin.READER,
    /** Which of these words (expression, reading) are in the word list, as [WordRepository.key]s. */
    private val savedAmong: suspend (Collection<Pair<String, String>>) -> Set<String> = { emptySet() },
    /** Where a tap's word is saved: one that outlives the reader (null: [viewModelScope]), so Back right after a tap keeps it. */
    private val recordScope: CoroutineScope? = null,
) : ViewModel() {
    private val recordsTaps = origin == LookupOrigin.READER

    /**
     * Whether opening the panel for [tap] records a lookup: a tap in a book does, a long press
     * (selecting text) does not; the panel's explicit actions (star, Anki, ...) still save the word.
     */
    private fun recordsOnOpen(tap: TapLookup) = recordsTaps && !tap.bySelection

    /**
     * Whether the tap's lookup of [best] is saved: not for a grammar word (の, は, です:
     * [LookupGroups.isGrammarWord]) or a letter left over ([LookupGroups.isLeftover]), which the panel still shows
     * but the word list has no use for.
     */
    private fun recordsMatch(tap: TapLookup, best: LookupGroup) = recordsOnOpen(tap) && !LookupGroups.isGrammarWord(best) && !LookupGroups.isLeftover(best, tap.sentence, tap.sentenceOffset)

    // The open library book, still being looked up right after ttu opens it.
    private var book: Deferred<ReadingBook?>? = null

    private val _panel = MutableStateFlow<LookupPanelState?>(null)
    val panel: StateFlow<LookupPanelState?> = _panel.asStateFlow()

    private val _highlight = MutableStateFlow<Highlight?>(null)

    /**
     * What is marked in the book: the panel's word, set as soon as the lookup has found it,
     * before the panel is built, so the book marks it while the panel is still being drawn.
     */
    val highlight: StateFlow<Highlight?> = _highlight.asStateFlow()

    private var lookupJob: Job? = null
    private var enrichJob: Job? = null
    private var activeTap: TapLookup? = null
    private var lookupCount = 0L

    /** What the lookups of one tap in the book changed, by the saved word's key, until the tap is replaced. */
    private var counted: Pair<TapLookup, List<CountedLookup>>? = null
    private val _countedTap = MutableStateFlow<TapLookup?>(null)

    /** The recording of the tap's best match (the tap, the word's key, what it changed), for the review offer. */
    private var tapRecording: Triple<TapLookup, String, Deferred<LookupUndo?>>? = null

    /** A tap the reader chose not to count: a lookup of it still being saved is taken back when it is. */
    private var discarded: TapLookup? = null

    /**
     * The tap in the book whose panel offers "Don't save this lookup" ([dontCount]); null if none. Every tap
     * that counts offers it, also one that changed nothing (a repeat): it then only closes the panel.
     */
    val countedTap: StateFlow<TapLookup?> = _countedTap.asStateFlow()

    private fun addCounted(tap: TapLookup, lookup: CountedLookup) {
        if (tap == discarded) {
            // "Don't save this lookup" came before the lookup was saved.
            viewModelScope.launch { takeBack(listOf(lookup)) }
            return
        }
        // A late lookup of an earlier tap stays counted; only the current tap can be taken back.
        if (tap != _countedTap.value) return
        val earlier = counted?.takeIf { it.first == tap }?.second.orEmpty()
        counted = tap to earlier + lookup
    }

    /** The reader meant to save the word [key] (star, Anki card, "+ Learn"): "Don't save this lookup" leaves it alone. */
    private fun keep(key: String) {
        val (tap, items) = counted ?: return
        counted = tap to items.filter { it.undo.key != key }
    }

    /**
     * "Don't save this lookup": takes back what the tap in the panel changed (a new word, a lost learned mark,
     * word progress, a lapsed card) and closes the panel. Earlier lookups of the word stay counted.
     * What was taken back goes to [changes], to be counted again by an undo.
     */
    fun dontCount() {
        val tap = _countedTap.value ?: return
        val items = counted?.takeIf { it.first == tap }?.second.orEmpty()
        counted = null
        discarded = tap
        _countedTap.value = null
        dismiss()
        if (items.isNotEmpty()) viewModelScope.launch { takeBack(items) }
    }

    private suspend fun takeBack(items: List<CountedLookup>, tell: Boolean = true) {
        val takenBack = mutableListOf<LookedUpWord>()
        for (item in items.asReversed()) {
            try {
                undoLookup(item.undo)
                takenBack += item.word
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log("Taking back a lookup failed: $e")
            }
        }
        if (tell && takenBack.isNotEmpty()) _changes.send(PanelChange.NotCounted(takenBack.asReversed()))
    }

    /**
     * The reader corrected the match of [tap] to the word [key]: what the earlier matches saved goes again, or
     * 洞 of 洞穴 would turn up in the review. A word starred or added to Anki meanwhile stays ([keep]).
     */
    private suspend fun replaceMatch(tap: TapLookup, key: String) {
        // One still being saved is counted when it is done.
        tapRecording?.takeIf { it.first == tap }?.third?.await()
        val (counted, items) = counted ?: return
        if (counted != tap) return
        val (same, earlier) = items.partition { it.undo.key == key }
        if (earlier.isEmpty()) return
        this.counted = tap to same
        // A tap on another word must not stop it halfway.
        withContext(NonCancellable) { takeBack(earlier, tell = false) }
    }

    /** The last tap and when its message came, until its panel is drawn ([onPanelDrawn]). */
    private var tapStarted: Pair<TapLookup, TimeMark>? = null
    private val wholeWord = WholeWord(wordStart, lookup)

    private val _ankiResults = Channel<Pair<String, AnkiResult>>(Channel.BUFFERED)

    /** How adding a word to Anki went (written form and result), to tell the reader. */
    val ankiResults: Flow<Pair<String, AnkiResult>> = _ankiResults.receiveAsFlow()

    private val _voiceProblems = Channel<VoiceProblem>(Channel.BUFFERED)

    /** Why a word couldn't be said, to tell the reader. */
    val voiceProblems: Flow<VoiceProblem> = _voiceProblems.receiveAsFlow()

    /** Says [group]'s word: its corrected reading if any, else its reading, which a voice can't misread. */
    fun listen(group: LookupGroup) {
        val state = _panel.value as? LookupPanelState.Results
        val override = state?.furigana?.get(WordRepository.key(group.expression, group.reading)).orEmpty()
        val spoken = FuriganaOverride.reading(group.expression, group.reading, override).ifEmpty { group.expression }
        viewModelScope.launch {
            say(group.expression, spoken)?.let { _voiceProblems.send(it) }
        }
    }

    private var readJob: Job? = null

    /** Reads the tapped sentence aloud; a second press starts it again. */
    fun readSentence() {
        val sentence = _panel.value?.tap?.sentence?.takeIf { it.isNotBlank() } ?: return
        readJob?.cancel()
        readJob = viewModelScope.launch {
            readAloud(sentence)?.let { _voiceProblems.send(it) }
        }
    }

    private fun stopReading() {
        readJob?.cancel()
        readJob = null
        stopSpeaking()
    }

    override fun onCleared() {
        stopReading()
    }

    fun onTap(tapped: TapLookup) {
        lookupJob?.cancel()
        enrichJob?.cancel()
        activeTap = tapped
        counted = null
        discarded = null
        _countedTap.value = tapped.takeIf { recordsOnOpen(it) }
        val lookupId = ++lookupCount
        lookupJob = viewModelScope.launch {
            val start = TimeSource.Monotonic.markNow()
            tapStarted = tapped to start
            // Deinflection and matching take up to ~20 ms on older phones: not on the main thread,
            // where the reader draws.
            val (tap, result, prefixLongest) = try {
                withContext(compute) { lookUpTap(tapped) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // A damaged dictionary row must not take the app down on a tap.
                log("Lookup failed: $e")
                show(LookupPanelState.NothingFound(tapped))
                return@launch
            }
            if (tap != tapped) {
                activeTap = tap
                _countedTap.value = tap.takeIf { recordsOnOpen(it) }
                tapStarted = tap to start
            }
            log("Lookup of ${tap.text.length} chars: ${result.entries.size} entries in ${start.elapsedNow()}")
            if (result.entries.isNotEmpty()) {
                _highlight.value = Highlight(lookupId, result.matchedLength, tap.tapNumber, tap.fromRubyBase, back = tap.back)
                log("Mark sent ${start.elapsedNow()} after the tap's message")
            }
            // Keep the previous panel on screen until the new result is ready, to avoid flicker.
            show(when {
                !result.dictionariesAvailable -> LookupPanelState.NoDictionaries(tap)
                result.entries.isEmpty() -> {
                    // A kanji no word starts with (often a name) is still worth explaining.
                    val first = tap.text.takeIf { it.isNotEmpty() }
                        ?.let { String(Character.toChars(it.codePointAt(0))) }.orEmpty()
                    kanjiOf(first)[first]
                        ?.let { LookupPanelState.Kanji(tap, it, highlight = Highlight(lookupId, first.length, tap.tapNumber, tap.fromRubyBase, back = tap.back)) }
                        ?: LookupPanelState.NothingFound(tap)
                }
                else -> {
                    val groups = try {
                        withContext(compute) { LookupGroups.from(result) }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        log("Grouping the lookup failed: $e")
                        show(LookupPanelState.NothingFound(tap))
                        return@launch
                    }
                    val records = recordsMatch(tap, groups.first())
                    // A grammar word saves nothing, so there is nothing to take back.
                    if (!records) _countedTap.value = null
                    tapRecording = if (records) recordTap(tap, groups.first()) else null
                    LookupPanelState.Results(
                        tap = tap,
                        groups = groups,
                        highlight = Highlight(lookupId, result.matchedLength, tap.tapNumber, tap.fromRubyBase, back = tap.back),
                        longestMatch = prefixLongest,
                    )
                }
            })
            log("Panel shown ${start.elapsedNow()} after the tap's message")
            // Which words are in Anki (another app's content provider) and the kanji come a moment
            // later, while the panel slides in: waiting for them made every lookup slower. Run in
            // its own job so opening a referenced word or kanji doesn't drop the root word's marks.
            val groups = (_panel.value as? LookupPanelState.Results)?.takeIf { it.tap == tap }?.groups ?: return@launch
            val records = recordsMatch(tap, groups.first())
            enrichJob = viewModelScope.launch { enrichRoot(tap, groups, lookupId, records) }
        }
    }

    private suspend fun enrichRoot(tap: TapLookup, groups: List<LookupGroup>, lookupId: Long, records: Boolean) {
        // Run local DB reads concurrently and publish immediately without waiting on AnkiDroid IPC.
        coroutineScope {
            val ankiDeferred = async { wordsInAnki(groups) }
            val ignoredDeferred = async { ignoredWords(groups) }
            val learnedDeferred = async { learnedWords(groups, recorded = records) }
            val starredDeferred = async { starredWords(groups) }
            val furiganaDeferred = async { furiganaOf(groups) }
            val kanjiDeferred = async { kanjiOf(groups) }
            val savedDeferred = async { savedWords(groups) }

            val ignored = ignoredDeferred.await()
            val learned = learnedDeferred.await()
            val starred = starredDeferred.await()
            val furigana = furiganaDeferred.await()
            val kanji = kanjiDeferred.await()
            val saved = savedDeferred.await()

            val bestKey = WordRepository.key(groups.first().expression, groups.first().reading)
            val learningHighlight = if (records && !groups.first().isName && bestKey !in ignored && bestKey !in learned) {
                _highlight.value?.takeIf { it.lookupId == lookupId }?.copy(learning = true)
            } else {
                null
            }
            updateRootResults(tap) {
                it.copy(
                    highlight = learningHighlight ?: it.highlight,
                    starred = starred,
                    ignored = ignored,
                    learned = learned,
                    furigana = furigana,
                    kanji = kanji,
                    saved = if (recordsTaps) it.saved else saved,
                )
            }
            if (learningHighlight != null) _highlight.value = learningHighlight

            val inAnki = ankiDeferred.await()
            if (inAnki.isNotEmpty()) {
                updateRootResults(tap) { it.copy(inAnki = inAnki) }
            }
        }
        offerReview(tap)
        val best = groups.first()
        if (hasNote(best.expression, best.reading)) {
            updateRootResults(tap) { it.copy(inAnki = it.inAnki + WordRepository.key(best.expression, best.reading)) }
        }
    }

    /**
     * The lookup of [tap]: from the start of its ruby base when a word there covers the whole base
     * with the base's furigana (東京 for a tap on 京 under とうきょう), else from the tapped character.
     * For a multi-word drag selection (`bySelection`), entries for later words in the selected span
     * are appended after the starting word's results (ranked lower). Returns the resolved tap,
     * combined result, and the longest prefix match length from the start of the tap.
     */
    private suspend fun lookUpTap(tap: TapLookup): Triple<TapLookup, LookupResult, Int> {
        tap.fromRubyBase()?.let { base ->
            val result = lookup(base.text, base.ruby)
            if (base.foundWholeRubyBase(result)) {
                return Triple(base, result, result.entries.maxOfOrNull { it.source.length } ?: 0)
            }
        }
        wholeWord.of(tap)?.let { (word, result) ->
            return Triple(word, result, result.entries.maxOfOrNull { it.source.length } ?: 0)
        }
        val first = SentenceContext.apply(lookup(tap.text, tap.ruby), tap.sentence, tap.sentenceOffset)
        val prefixLongest = first.entries.maxOfOrNull { it.source.length } ?: 0
        if (!tap.bySelection || first.entries.isEmpty() || first.matchedLength >= tap.text.length) {
            return Triple(tap, first, prefixLongest)
        }
        return Triple(tap, withRemainderMatches(tap.text, tap.ruby, first), prefixLongest)
    }

    /**
     * Appends dictionary matches for the part of a drag selection after the initial prefix match
     * (e.g. 今度学校 → 今度 first, 学校 ranked lower below it), skipping duplicates and keeping
     * the starting word's ranking intact.
     */
    private suspend fun withRemainderMatches(
        text: String,
        ruby: List<RubySpan>,
        first: LookupResult,
    ): LookupResult {
        val entries = first.entries.toMutableList()
        val meta = first.meta.toMutableMap()
        val seenWords = entries.mapTo(HashSet()) { it.term.expression to it.term.reading }
        var offset = first.matchedLength
        var segments = 0
        while (offset < text.length && segments < MAX_SELECTION_SEGMENTS) {
            val cp = text.codePointAt(offset)
            if (Character.isWhitespace(cp) || isPunctuationOrSymbol(cp)) {
                offset += Character.charCount(cp)
                continue
            }
            val rest = text.substring(offset)
            val restRuby = ruby.mapNotNull { span ->
                val s = span.start - offset
                val e = span.end - offset
                if (s >= 0 && e <= rest.length && e > s) RubySpan(s, e, span.reading) else null
            }
            val more = lookup(rest, restRuby)
            if (more.entries.isEmpty()) {
                offset += Character.charCount(cp)
                continue
            }
            val addedWords = HashSet<Pair<String, String>>()
            for (entry in more.entries) {
                val word = entry.term.expression to entry.term.reading
                if (word !in seenWords) {
                    entries += entry
                    addedWords += word
                }
            }
            seenWords += addedWords
            meta.putAll(more.meta)
            offset += more.matchedLength.coerceAtLeast(Character.charCount(cp))
            segments++
        }
        return first.copy(entries = entries, meta = meta)
    }

    private fun isPunctuationOrSymbol(cp: Int): Boolean = when (Character.getType(cp)) {
        Character.CONNECTOR_PUNCTUATION.toInt(),
        Character.DASH_PUNCTUATION.toInt(),
        Character.START_PUNCTUATION.toInt(),
        Character.END_PUNCTUATION.toInt(),
        Character.INITIAL_QUOTE_PUNCTUATION.toInt(),
        Character.FINAL_QUOTE_PUNCTUATION.toInt(),
        Character.OTHER_PUNCTUATION.toInt(),
        Character.MATH_SYMBOL.toInt(),
        Character.CURRENCY_SYMBOL.toInt(),
        Character.MODIFIER_SYMBOL.toInt(),
        Character.OTHER_SYMBOL.toInt(),
        -> true
        else -> false
    }

    /**
     * Makes the matched text one character shorter or longer ([longer]) and looks it up again from
     * the same start, within the tap's text; the mark in the book follows. The word the final
     * match finds is saved like a tap's, in place of the ones before it ([replaceMatch]; a word looked up again in the same sentence soon after
     * counts once).
     */
    fun changeMatch(longer: Boolean) {
        val current = _panel.value as? LookupPanelState.Results ?: return
        if (current.previous != null) return
        val tap = current.tap
        val length = current.highlight.length
        val candidates = if (longer) {
            MatchLength.longer(tap.text, length, current.longestMatch)
        } else {
            listOfNotNull(MatchLength.shorter(tap.text, length))
        }
        if (candidates.isEmpty()) return
        lookupJob?.cancel()
        enrichJob?.cancel()
        val lookupId = ++lookupCount
        lookupJob = viewModelScope.launch {
            var found: LookupResult? = null
            val groups = try {
                for (candidate in candidates) {
                    val result = withContext(compute) {
                        lookup(tap.text.substring(0, candidate), tap.ruby.filter { it.end <= candidate })
                    }
                    // Longer: a prefix that matches nothing new is passed over for the next.
                    if (result.entries.isNotEmpty() && (!longer || result.matchedLength > length)) {
                        found = result
                        break
                    }
                }
                val match = found
                if (match == null) null else withContext(compute) { LookupGroups.from(match) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // A damaged dictionary row must not take the app down: the panel stays as it was.
                log("Changing the match failed: $e")
                return@launch
            }
            if (found == null || groups == null) {
                // Nothing there: hide the button instead of leaving one that does nothing.
                updateResults(tap) { if (longer) it.copy(longestMatch = length) else it.copy(shortestMatch = length) }
                return@launch
            }
            replaceMatch(tap, WordRepository.key(groups.first().expression, groups.first().reading))
            val records = recordsMatch(tap, groups.first())
            // A tap on a grammar word offered nothing to take back until this match saved a word.
            if (records && _countedTap.value == null && tap != discarded) _countedTap.value = tap
            tapRecording = if (records) recordTap(tap, groups.first()) else null
            val highlight = Highlight(lookupId, found.matchedLength, tap.tapNumber, tap.fromRubyBase, back = tap.back)
            // From the panel as it is now, not the copy taken before: an Anki add started meanwhile
            // keeps its spinner.
            updateResults(tap) { it.copy(groups = groups, highlight = highlight, inAnki = emptySet(), starred = emptySet(), ignored = emptySet(), learned = emptySet(), furigana = emptyMap(), kanji = emptyMap(), due = null) }
            _highlight.value = highlight
            enrichJob = viewModelScope.launch { enrichRoot(tap, groups, lookupId, records) }
        }
    }

    /**
     * The reader says that [group], another result of the tap, is the word meant: saved in place of the one the
     * tap saved ([replaceMatch]), or 歯 is reviewed for the は of 竹のは.
     */
    fun saveInstead(group: LookupGroup) {
        val state = _panel.value as? LookupPanelState.Results ?: return
        if (state.previous != null) return
        val tap = state.tap
        val key = WordRepository.key(group.expression, group.reading)
        val first = state.groups.first()
        viewModelScope.launch {
            replaceMatch(tap, key)
            if (_countedTap.value == null && tap != discarded) _countedTap.value = tap
            val recording = recordTap(tap, group)
            tapRecording = recording
            recording.third.await()
            val saved = try {
                savedAmong(listOf(first, group).map { it.expression to it.reading })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emptySet()
            }
            updateResults(tap) { it.copy(saved = saved + key, due = null) }
        }
    }

    /**
     * Shows [group], a result of a dictionary search, in the panel: nothing is saved until
     * [learn] (or a star or an Anki card).
     */
    fun showSearched(group: LookupGroup) {
        lookupJob?.cancel()
        enrichJob?.cancel()
        activeTap = null
        stopReading()
        lookupJob = viewModelScope.launch { showGroups(listOf(group)) }
    }

    /**
     * Looks up [expression] and shows the entries for it, [reading] first: a word from the
     * word list picked in a search. Saves nothing.
     */
    fun showSearched(expression: String, reading: String) {
        lookupJob?.cancel()
        enrichJob?.cancel()
        activeTap = null
        stopReading()
        lookupJob = viewModelScope.launch {
            val groups = try {
                val result = withContext(compute) { lookup(expression, emptyList()) }
                withContext(compute) { LookupGroups.from(result) }
                    .filter { it.expression == expression }
                    .sortedBy { it.reading != reading }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // A damaged dictionary row must not take the app down on a search result.
                log("Showing a searched word failed: $e")
                emptyList()
            }
            if (groups.isEmpty()) {
                show(LookupPanelState.NothingFound(TapLookup(text = expression, sentence = "", sentenceOffset = 0)))
            } else {
                showGroups(groups)
            }
        }
    }

    private suspend fun showGroups(groups: List<LookupGroup>) {
        val expression = groups.first().expression
        val tap = TapLookup(text = expression, sentence = "", sentenceOffset = 0)
        val length = expression.length
        show(
            LookupPanelState.Results(
                tap = tap,
                groups = groups,
                highlight = Highlight(++lookupCount, length),
                // No shorter or longer match: the word was chosen, not tapped in a text.
                longestMatch = length,
                shortestMatch = length,
            ),
        )
        refreshMarks(tap, groups)
    }

    /** Anki, star, kept and kanji of [groups] in the panel of [tap]. */
    private suspend fun refreshMarks(tap: TapLookup, groups: List<LookupGroup>) {
        val inAnki = wordsInAnki(groups)
        val starred = starredWords(groups)
        val ignored = ignoredWords(groups)
        val learned = learnedWords(groups, recorded = false)
        val saved = savedWords(groups)
        val furigana = furiganaOf(groups)
        val kanji = kanjiOf(groups)
        updateResults(tap) { it.copy(inAnki = inAnki, starred = starred, ignored = ignored, learned = learned, saved = if (recordsTaps) it.saved else saved, furigana = furigana, kanji = kanji) }
    }

    /** "+ Learn" in a search or on a review card, where a lookup saves nothing by itself: saves [group] to the word list. */
    fun learn(group: LookupGroup) {
        val state = _panel.value as? LookupPanelState.Results ?: return
        val tap = state.tap
        val key = WordRepository.key(group.expression, group.reading)
        updateResults(tap) { it.copy(saved = it.saved + key) }
        keep(key)
        viewModelScope.launch {
            record(tap, group).join()
            val saved = savedWords(state.groups)
            updateResults(tap) { it.copy(saved = saved) }
        }
    }

    /**
     * Looks up [word], referenced in a definition or the text from a tapped Japanese character on
     * (longest match, see [app.honmani.reader.lookup.NestedLookup]), and shows it in the panel;
     * back returns to the results before, as many levels deep as were opened. Never counted or
     * saved: it wasn't read in the book.
     */
    fun lookupWord(word: String) {
        val current = _panel.value as? LookupPanelState.Results ?: return
        lookupJob?.cancel()
        activeTap = current.tap
        lookupJob = viewModelScope.launch {
            val groups = try {
                val result = withContext(compute) { lookup(word, emptyList()) }
                if (result.entries.isEmpty()) return@launch
                withContext(compute) { LookupGroups.from(result) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // A damaged dictionary row must not take the app down: the panel stays as it was.
                log("Looking up a referenced word failed: $e")
                return@launch
            }
            val inAnki = wordsInAnki(groups)
            val starred = starredWords(groups)
            val ignored = ignoredWords(groups)
            val learned = learnedWords(groups, recorded = false)
            val saved = savedWords(groups)
            val furigana = furiganaOf(groups)
            val kanji = kanjiOf(groups)
            // Take the latest panel as previous so root enrichment that landed while this nested
            // lookup was running is preserved when going back.
            val latest = (_panel.value as? LookupPanelState.Results)
                ?.takeIf { it.tap == current.tap && it.groups == current.groups }
                ?: current
            show(
                latest.copy(
                    groups = groups,
                    inAnki = inAnki,
                    // The marks of these words, not of the words the panel showed before.
                    starred = starred,
                    ignored = ignored,
                    learned = learned,
                    saved = saved,
                    furigana = furigana,
                    addingToAnki = emptySet(),
                    due = null,
                    previous = latest,
                    kanji = kanji,
                ),
            )
        }
    }

    /** Shows [character], a kanji of the words in the panel; back returns to them. */
    fun showKanji(character: String) {
        val current = _panel.value as? LookupPanelState.Results ?: return
        val kanji = current.kanji[character] ?: return
        lookupJob?.cancel()
        activeTap = current.tap
        show(LookupPanelState.Kanji(current.tap, kanji, previous = current))
    }

    /** Back from a referenced word or a kanji; false if the panel shows a tap in the book. */
    fun back(): Boolean {
        val previous = when (val panel = _panel.value) {
            is LookupPanelState.Results -> panel.previous
            is LookupPanelState.Kanji -> panel.previous
            else -> null
        } ?: return false
        lookupJob?.cancel()
        activeTap = previous.tap
        show(previous)
        return true
    }

    private suspend fun kanjiOf(groups: List<LookupGroup>): Map<String, KanjiInfo> =
        kanjiOf(groups.joinToString("") { it.expression })

    /** Kanji entries for [text]; a failure only means no kanji to show. */
    private suspend fun kanjiOf(text: String): Map<String, KanjiInfo> = try {
        if (text.isEmpty()) emptyMap() else lookupKanji(text)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        log("Kanji lookup failed: $e")
        emptyMap()
    }

    private suspend fun wordsInAnki(groups: List<LookupGroup>): Set<String> = try {
        inAnki(groups.map { it.expression })
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        log("Checking Anki words failed: $e")
        emptySet()
    }

    private suspend fun savedWords(groups: List<LookupGroup>): Set<String> = try {
        if (recordsTaps) emptySet() else savedAmong(groups.map { it.expression to it.reading })
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        emptySet()
    }

    private suspend fun starredWords(groups: List<LookupGroup>): Set<String> = try {
        starredAmong(groups.map { it.expression to it.reading })
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        log("Checking starred words failed: $e")
        emptySet()
    }

    /** The last saved value of a star or ignore mark with saves in flight, and how many are. */
    private class PendingToggle(var value: Boolean, var count: Int = 0)

    private val starPending = HashMap<String, PendingToggle>()
    private val ignorePending = HashMap<String, PendingToggle>()

    /** [shown] is the mark before this toggle; with saves already in flight, their last saved value stands. */
    private fun beginToggle(pending: HashMap<String, PendingToggle>, key: String, shown: Boolean): PendingToggle =
        pending.getOrPut(key) { PendingToggle(shown) }.also { it.count++ }

    private fun endToggle(pending: HashMap<String, PendingToggle>, key: String, toggle: PendingToggle) {
        if (--toggle.count == 0 && pending[key] === toggle) pending.remove(key)
    }

    /**
     * Stars or unstars [group] of the tapped text. The word is saved first if this lookup hasn't
     * (only the best match of a tap is), as when adding it to Anki.
     */
    fun setStarred(group: LookupGroup, starred: Boolean) {
        val state = _panel.value as? LookupPanelState.Results ?: return
        val tap = state.tap
        val key = WordRepository.key(group.expression, group.reading)
        val saved = beginToggle(starPending, key, key in state.starred)
        updateResults(tap) { it.copy(starred = if (starred) it.starred + key else it.starred - key, ignored = if (starred) it.ignored - key else it.ignored) }
        keep(key)
        viewModelScope.launch {
            try {
                if (state.previous == null) record(tap, group).join()
                saveStar(group.expression, group.reading, starred)
                saved.value = starred
                if (starred) _sounds.tryEmit(UiSound.CONFIRM)
                if (!recordsTaps) updateResults(tap) { it.copy(saved = it.saved + key) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log("Starring a word failed: $e")
                // Back to what is saved, not a flip of whatever the panel shows now.
                updateResults(tap) { it.copy(starred = if (saved.value) it.starred + key else it.starred - key) }
            } finally {
                endToggle(starPending, key, saved)
            }
        }
    }

    private suspend fun furiganaOf(groups: List<LookupGroup>): Map<String, String> = try {
        furiganaAmong(groups.map { it.expression to it.reading })
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        log("Checking furigana corrections failed: $e")
        emptyMap()
    }

    /**
     * Saves the furigana correction [furigana] (blank removes it) of [group]. The word is saved
     * first if this lookup hasn't (only the best match of a tap is), like starring it; the panel
     * shows the new furigana at once.
     */
    fun setFurigana(group: LookupGroup, furigana: String) {
        val state = _panel.value as? LookupPanelState.Results ?: return
        if (state.previous != null) return
        val tap = state.tap
        val key = WordRepository.key(group.expression, group.reading)
        val before = state.furigana[key]
        fun change(value: String?) = { it: LookupPanelState.Results ->
            it.copy(furigana = if (value.isNullOrEmpty()) it.furigana - key else it.furigana + (key to value))
        }
        updateResults(tap, change(furigana))
        keep(key)
        viewModelScope.launch {
            try {
                record(tap, group).join()
                saveFurigana(group.expression, group.reading, furigana)
                if (!recordsTaps) updateResults(tap) { it.copy(saved = it.saved + key) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log("Saving furigana failed: $e")
                updateResults(tap, change(before))
            }
        }
    }

    /** Keeps [meaning] for the cards of [group], which is saved first if this lookup hasn't. */
    fun setMeaning(group: LookupGroup, meaning: String) {
        val state = _panel.value as? LookupPanelState.Results ?: return
        if (state.previous != null) return
        val tap = state.tap
        val key = WordRepository.key(group.expression, group.reading)
        keep(key)
        viewModelScope.launch {
            try {
                record(tap, group).join()
                saveMeaning(group.expression, group.reading, meaning)
                if (!recordsTaps) updateResults(tap) { it.copy(saved = it.saved + key) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log("Saving the meaning failed: $e")
            }
        }
    }

    private suspend fun ignoredWords(groups: List<LookupGroup>): Set<String> = try {
        ignoredAmong(groups.map { it.expression to it.reading })
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        log("Checking ignored words failed: $e")
        emptySet()
    }

    /**
     * Ignores or un-ignores [group] of the tapped text. The word is saved first if this lookup
     * hasn't (only the best match of a tap is), like starring it.
     */
    fun setIgnored(group: LookupGroup, ignored: Boolean) {
        val state = _panel.value as? LookupPanelState.Results ?: return
        val tap = state.tap
        val key = WordRepository.key(group.expression, group.reading)
        val saved = beginToggle(ignorePending, key, key in state.ignored)
        updateResults(tap) { it.copy(ignored = if (ignored) it.ignored + key else it.ignored - key) }
        keep(key)
        viewModelScope.launch {
            try {
                if (state.previous == null) record(tap, group).join()
                saveIgnored(group.expression, group.reading, ignored)
                saved.value = ignored
                if (!recordsTaps) updateResults(tap) { it.copy(saved = it.saved + key) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log("Ignoring a word failed: $e")
                updateResults(tap) { it.copy(ignored = if (saved.value) it.ignored + key else it.ignored - key) }
            } finally {
                endToggle(ignorePending, key, saved)
            }
        }
    }

    /**
     * The known words among [groups]. A tap's lookup of its best match ([recorded]) moves that word
     * back to Learning, so it never counts here, whether or not the recording has been written yet.
     */
    /** Waits until the tap's own lookup of the word [key] is saved, if [tap] recorded that word; failures are its own. */
    private suspend fun awaitTapRecording(tap: TapLookup, key: String) {
        val (recordedTap, recordedKey, recording) = tapRecording ?: return
        if (recordedTap != tap || recordedKey != key) return
        try {
            recording.await()
        } catch (e: CancellationException) {
            // The tap's recording was cancelled (the reader closed), not this action.
            currentCoroutineContext().ensureActive()
        } catch (_: Exception) {
            // Logged where it was recorded; this action records the word itself.
        }
    }

    private fun recordTap(tap: TapLookup, best: LookupGroup) =
        Triple(tap, WordRepository.key(best.expression, best.reading), record(tap, best, taps = true))

    /**
     * Once the tap's own lookup is saved (it may lapse the card: the check needs what it changed),
     * marks the tapped word due if the review screen would ask it today.
     */
    private suspend fun offerReview(tap: TapLookup) {
        val (recordedTap, key, recording) = tapRecording?.takeIf { it.first == tap } ?: return
        val group = rootResults(recordedTap)?.groups?.firstOrNull() ?: return
        if (WordRepository.key(group.expression, group.reading) != key) return
        recording.await()
        // Also when this tap was a repeat and changed nothing. Names are kept, but not to be learned.
        if (recordsTaps && !group.isName) {
            val saved = try {
                savedAmong(listOf(group.expression to group.reading))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emptySet()
            }
            if (key in saved) updateRootResults(tap) { it.copy(saved = it.saved + key) }
        }
        val due = try {
            dueInReview(group.expression, group.reading, recording.await())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log("Checking a due review failed: $e")
            false
        }
        if (!due) return
        updateRootResults(tap) { panel ->
            val first = panel.groups.firstOrNull()
            if (first != null && WordRepository.key(first.expression, first.reading) == key) panel.copy(due = key) else panel
        }
    }

    /**
     * Forgot or Got it ([gotIt]) for the tapped word due for review, graded as on the review screen
     * from the card as it was before this tap. The snackbar tells when it comes next and can undo it.
     */
    fun reviewWord(group: LookupGroup, gotIt: Boolean) {
        val state = _panel.value as? LookupPanelState.Results ?: return
        val key = WordRepository.key(group.expression, group.reading)
        if (state.previous != null || state.due != key) return
        val tap = state.tap
        val recording = tapRecording?.takeIf { it.first == tap && it.second == key }?.third ?: return
        updateResults(tap) { it.copy(due = null) }
        // A deliberate answer: "Don't save this lookup" leaves the word alone.
        keep(key)
        viewModelScope.launch {
            try {
                val undo = gradeReview(group.expression, group.reading, gotIt, recording.await())
                if (undo == null) {
                    log("A review from the panel was refused")
                    return@launch
                }
                if (undo.markedLearned) updateResults(tap) { it.copy(learned = it.learned + key) }
                _haptics.tryEmit(if (gotIt) Haptic.Confirm else Haptic.Reject)
                _sounds.tryEmit(if (gotIt) UiSound.GOT_IT else UiSound.FORGOT)
                _changes.send(PanelChange.Reviewed(group.expression, group.reading, gotIt, undo, tap))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log("Reviewing a word failed: $e")
                updateResults(tap) { it.copy(due = key) }
            }
        }
    }

    private suspend fun learnedWords(groups: List<LookupGroup>, recorded: Boolean): Set<String> = try {
        val learned = learnedAmong(groups.map { it.expression to it.reading })
        if (recorded) learned - WordRepository.key(groups.first().expression, groups.first().reading) else learned
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        log("Checking known words failed: $e")
        emptySet()
    }

    private val _changes = Channel<PanelChange>(Channel.BUFFERED)

    /** Changes made from the panel (a word moved to Known or removed), to offer an undo for. */
    val changes: Flow<PanelChange> = _changes.receiveAsFlow()

    private val _haptics = MutableSharedFlow<Haptic>(extraBufferCapacity = 1)

    /** Tactile cues emitted immediately on confirmed panel actions (never delayed behind snackbars or replayed). */
    val haptics: SharedFlow<Haptic> = _haptics.asSharedFlow()

    private val _sounds = MutableSharedFlow<UiSound>(extraBufferCapacity = 1)

    /** Soft sound cues emitted on confirmed panel actions (never delayed behind snackbars or replayed). */
    val sounds: SharedFlow<UiSound> = _sounds.asSharedFlow()

    /**
     * "Mark as learned" for [group] of the tapped text: saves the word first if this lookup hasn't
     * (only the best match of a tap is), then moves it to Known, as the word list's action does.
     * A later lookup moves it back to Learning, as for any known word.
     */
    fun markLearned(group: LookupGroup) {
        val state = _panel.value as? LookupPanelState.Results ?: return
        if (state.previous != null) return
        val tap = state.tap
        val key = WordRepository.key(group.expression, group.reading)
        if (key in state.learned) return
        updateResults(tap) { it.copy(learned = it.learned + key) }
        keep(key)
        viewModelScope.launch {
            try {
                // The tap's own lookup of this word first: recorded after this action's, it would be
                // the repeat (nothing saved) and Undo, taking back this action's lookup, would delete
                // the word the tap saved.
                awaitTapRecording(tap, key)
                val recorded = record(tap, group)
                val lookup = try {
                    recorded.await()
                } catch (e: CancellationException) {
                    // The recording was cancelled (the reader closed), not this action.
                    ensureActive()
                    null
                }
                saveLearned(group.expression, group.reading)
                if (!recordsTaps) updateResults(tap) { it.copy(saved = it.saved + key) }
                _haptics.tryEmit(Haptic.Confirm)
                _sounds.tryEmit(UiSound.CONFIRM)
                _changes.send(PanelChange.Learned(group.expression, group.reading, lookup))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log("Marking a word as learned failed: $e")
                updateResults(tap) { it.copy(learned = it.learned - key) }
            }
        }
    }

    /**
     * "Remove from Words" for [group], a saved word: deletes it as the word list's delete does,
     * so a later lookup saves it again.
     */
    fun removeWord(group: LookupGroup) {
        val state = _panel.value as? LookupPanelState.Results ?: return
        if (state.previous != null) return
        val tap = state.tap
        val key = WordRepository.key(group.expression, group.reading)
        if (key !in state.saved) return
        updateResults(tap) {
            it.copy(saved = it.saved - key, starred = it.starred - key, ignored = it.ignored - key, learned = it.learned - key)
        }
        keep(key)
        viewModelScope.launch {
            try {
                deleteWord(group.expression, group.reading)?.let { _changes.send(PanelChange.Removed(it)) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log("Removing a word failed: $e")
                updateResults(tap) { it.copy(saved = it.saved + key) }
            }
        }
    }

    /** Takes back [change]: the word goes back to Learning, a removed word comes back, a lookup counts again. */
    fun undo(change: PanelChange) {
        viewModelScope.launch {
            try {
                when (change) {
                    is PanelChange.Learned -> {
                        // Taking back the lookup this action recorded restores the word as it was
                        // (removes it if the action saved it); otherwise it goes back to Learning.
                        change.lookup?.let { undoLookup(it) }
                        if (change.lookup?.word == null) saveLearning(change.expression, change.reading)
                    }
                    is PanelChange.Removed -> restoreWord(change.deleted)
                    is PanelChange.Reviewed -> undoReview(change.undo)
                    is PanelChange.NotCounted -> change.words.forEach { recordLookup(it) }
                    is PanelChange.SentToAnki -> if (!takeBackCard(change.expression, change.reading, change.noteId)) {
                        _ankiResults.send(change.expression to AnkiResult.NotTakenBack)
                        return@launch
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log("Undoing a change failed: $e")
                return@launch
            }
            val key = WordRepository.key(change.expression, change.reading)
            _panel.update { panel ->
                if (panel !is LookupPanelState.Results) return@update panel
                when (change) {
                    is PanelChange.Learned -> {
                        val created = change.lookup?.word?.let { it.before == null } == true
                        panel.copy(learned = panel.learned - key, saved = if (created) panel.saved - key else panel.saved)
                    }
                    is PanelChange.Removed -> {
                        val word = change.deleted.word
                        fun Set<String>.with(on: Boolean) = if (on) this + key else this
                        panel.copy(
                            saved = panel.saved + key,
                            starred = panel.starred.with(word.starred),
                            ignored = panel.ignored.with(word.ignored),
                            learned = panel.learned.with(word.status == WordStatus.LEARNED),
                        )
                    }
                    is PanelChange.Reviewed -> {
                        // The same tap's panel offers the review again; it grades from the same card.
                        val first = panel.groups.firstOrNull()
                        if (panel.tap != change.tap || panel.previous != null || first == null ||
                            WordRepository.key(first.expression, first.reading) != key
                        ) {
                            panel
                        } else {
                            panel.copy(due = key, learned = if (change.undo.markedLearned) panel.learned - key else panel.learned)
                        }
                    }
                    // Its panel was closed, and one opened since shows its own lookup.
                    is PanelChange.NotCounted -> panel
                    is PanelChange.SentToAnki -> panel.copy(inAnki = panel.inAnki - key)
                }
            }
        }
    }

    /** Adds [group] from the panel to Anki, with the tapped sentence, and saves the word. */
    fun addToAnki(group: LookupGroup) {
        val state = _panel.value as? LookupPanelState.Results ?: return
        val tap = state.tap
        val key = WordRepository.key(group.expression, group.reading)
        if (key in state.addingToAnki) return
        updateResults(tap) { it.copy(addingToAnki = it.addingToAnki + key) }
        keep(key)
        // A word reached from a reference isn't in the tapped sentence: no sentence on its card.
        val fromBook = state.previous == null
        viewModelScope.launch {
            if (fromBook) record(tap, group).join()
            if (fromBook && !recordsTaps) updateResults(tap) { it.copy(saved = it.saved + key) }
            val start = tap.sentenceOffset.coerceIn(0, tap.sentence.length)
            val cardBook = awaitBook(book)
            val content = CardContent(
                expression = group.expression,
                reading = group.reading,
                senses = group.sections.firstOrNull()?.senses?.map { it.glosses }.orEmpty(),
                sentence = if (fromBook) tap.sentence else "",
                surfaceStart = if (fromBook) start else 0,
                surfaceEnd = if (fromBook) (start + group.source.length).coerceAtMost(tap.sentence.length) else 0,
                bookTitle = cardBook?.title,
                bookId = cardBook?.id,
                pitches = group.pitches,
                frequency = group.frequencies.firstOrNull()?.label,
                glossary = group.cardGlossary(),
                furigana = state.furigana[key].orEmpty(),
            )
            val result = try {
                addCard(content)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log("Adding to Anki failed: $e")
                AnkiResult.Failed(FailureReason.of(e))
            }
            val added = result is AnkiResult.Added || result == AnkiResult.AlreadyInAnki
            val stillVisible = _panel.value?.tap == tap
            _panel.update { panel ->
                when (panel) {
                    is LookupPanelState.Results -> panel.settled(tap, key, added)
                    // Back from a kanji or a referenced word returns to the panel that was waiting.
                    is LookupPanelState.Kanji -> panel.copy(previous = panel.previous?.settled(tap, key, added))
                    else -> panel
                }
            }
            if (stillVisible) {
                when (result) {
                    is AnkiResult.Added -> {
                        _haptics.tryEmit(Haptic.Confirm)
                        _sounds.tryEmit(UiSound.CONFIRM)
                    }
                    AnkiResult.AlreadyInAnki -> Unit
                    else -> _haptics.tryEmit(Haptic.Reject)
                }
            }
            if (result is AnkiResult.Added && result.audioProblem == null) {
                _changes.send(PanelChange.SentToAnki(group.expression, group.reading, result.noteId))
            } else {
                _ankiResults.send(group.expression to result)
            }
        }
    }

    /** The add of [key] for [tap] is over, here and in the results back would return to. */
    private fun LookupPanelState.Results.settled(tap: TapLookup, key: String, added: Boolean): LookupPanelState.Results {
        val here = if (this.tap == tap) {
            copy(inAnki = if (added) inAnki + key else inAnki, addingToAnki = addingToAnki - key)
        } else {
            this
        }
        return here.copy(previous = here.previous?.settled(tap, key, added))
    }

    /** Changes the panel's results if they are still those of [tap]. */
    private fun updateResults(tap: TapLookup, change: (LookupPanelState.Results) -> LookupPanelState.Results) {
        _panel.update { panel ->
            if (panel is LookupPanelState.Results && panel.tap == tap) change(panel) else panel
        }
    }

    /** The root [LookupPanelState.Results] for [tap], even if a referenced word or kanji is open over it. */
    private fun rootResults(tap: TapLookup): LookupPanelState.Results? {
        var cur: LookupPanelState.Results? = when (val panel = _panel.value) {
            is LookupPanelState.Results -> panel
            is LookupPanelState.Kanji -> panel.previous
            else -> null
        }
        while (cur?.previous != null) cur = cur.previous
        return cur?.takeIf { it.tap == tap }
    }

    /** Updates the root [LookupPanelState.Results] for [tap], even through a nested back stack. */
    private fun updateRootResults(tap: TapLookup, change: (LookupPanelState.Results) -> LookupPanelState.Results) {
        fun LookupPanelState.Results.updateRoot(): LookupPanelState.Results = when {
            previous != null -> copy(previous = previous.updateRoot())
            this.tap == tap -> change(this)
            else -> this
        }
        _panel.update { panel ->
            when (panel) {
                is LookupPanelState.Results -> panel.updateRoot()
                is LookupPanelState.Kanji -> panel.copy(previous = panel.previous?.updateRoot())
                else -> panel
            }
        }
    }

    /** ttu opened a book (or closed it: null); lookups are recorded with the library book. */
    fun onBookChanged(ttuId: Long?) {
        // Not cancelled: a lookup tapped just before still waits for it.
        book = ttuId?.let { viewModelScope.async { findBook(it) } }
    }

    private suspend fun awaitBook(open: Deferred<ReadingBook?>?): ReadingBook? =
        try {
            open?.await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }

    /** Saves a match (the best one on a tap) to the word list, independently of later taps. */
    private fun record(tap: TapLookup, best: LookupGroup, taps: Boolean = false): Deferred<LookupUndo?> {
        val word = LookedUpWord(
            expression = best.expression,
            reading = best.reading,
            gloss = best.sections.firstOrNull()?.senses?.firstOrNull()?.glosses?.joinToString("; ").orEmpty(),
            // A search's text is what was typed ("taberu"): the word stands for itself.
            surface = if (recordsTaps) best.source else best.expression,
            sentence = tap.sentence,
            surfaceStart = tap.sentenceOffset,
            origin = origin,
            position = tap.position,
            isName = best.isName,
        )
        val openBook = book
        return (recordScope ?: viewModelScope).async(Dispatchers.Main.immediate) {
            try {
                // A tap right after the book opened comes before findBook has answered.
                val found = try {
                    awaitBook(openBook)
                } catch (e: CancellationException) {
                    // The reader closed before the book was found: saved without it.
                    ensureActive()
                    null
                }
                val inBook = word.copy(bookId = found?.id, bookTitle = found?.title)
                val undo = recordLookup(inBook)
                // Only the lookups a tap made by itself can be taken back, not a word the reader chose to save.
                if (taps && undo != null) addCounted(tap, CountedLookup(undo, inBook))
                undo
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The word list is a convenience; a failed write must not disturb reading.
                log("Recording a lookup failed: $e")
                null
            }
        }
    }

    /** Closes the panel only if no newer tap has taken over (e.g. a swipe-close finishing mid-lookup). */
    fun dismiss(tap: TapLookup) {
        if (activeTap != null && activeTap != tap) return
        dismiss()
    }

    fun dismiss() {
        activeTap = null
        stopReading()
        lookupJob?.cancel()
        enrichJob?.cancel()
        show(null)
    }

    private val _menuOpen = MutableStateFlow(false)

    /** The reader's bottom menu is open (a tap on the footer of the page, `reader-menu.js`). */
    val menuOpen: StateFlow<Boolean> = _menuOpen.asStateFlow()

    private val _closeRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Asks the reader to leave the book, as back does; one item per request. */
    val closeRequests: SharedFlow<Unit> = _closeRequests.asSharedFlow()

    /** Opens the bottom menu; a lookup panel open at the time closes. */
    fun openMenu() {
        dismiss()
        _menuOpen.value = true
    }

    fun closeMenu() {
        _menuOpen.value = false
    }

    /** The menu's Close book: the menu closes and the reader goes back to the book list. */
    fun closeBook() {
        _menuOpen.value = false
        _closeRequests.tryEmit(Unit)
    }

    /** The panel showing [state] has been drawn: logs how long after its tap's message, once per tap. */
    fun onPanelDrawn(state: LookupPanelState) {
        val start = tapStarted?.takeIf { it.first == state.tap }?.second ?: return
        tapStarted = null
        log("Panel drawn ${start.elapsedNow()} after the tap's message")
    }

    /** Shows [state] in the panel (null: closes it) and marks its word in the book. */
    private fun show(state: LookupPanelState?) {
        _panel.value = state
        _highlight.value = when (state) {
            is LookupPanelState.Results -> state.highlight
            is LookupPanelState.Kanji -> state.highlight
            else -> null
        }
    }

    companion object {
        /** Extra words looked up after the first match in a multi-word drag selection. */
        private const val MAX_SELECTION_SEGMENTS = 3

        fun factory(container: HonmaniContainer) = factory(container, LookupOrigin.READER)

        /** For the dictionary search in Words: saves words only when asked. */
        fun searchFactory(container: HonmaniContainer) = factory(container, LookupOrigin.SEARCH)

        /** For lookups on a review card: saves nothing, and a lookup there never counts as a lapse. */
        fun reviewFactory(container: HonmaniContainer) = factory(container, LookupOrigin.REVIEW)

        private fun factory(container: HonmaniContainer, origin: LookupOrigin) = viewModelFactory {
            initializer {
                val lookup = container.dictionaryLookup
                ReaderViewModel(
                    lookup = { text, ruby -> lookup.lookup(text, ruby) },
                    log = container::logLookup,
                    wordStart = { sentence, index -> if (origin != LookupOrigin.SEARCH) container.wordMarker.wordStart(sentence, index) else null },
                    ttuLibrary = container.ttuLibrary,
                    booksDir = container.booksDir,
                    recordLookup = { word -> container.lookupRecorder.record(word) },
                    undoLookup = { container.lookupRecorder.undo(it) },
                    findBook = { ttuId ->
                        container.bookDao.findByTtuId(ttuId)?.let { ReadingBook(it.id, it.title) }
                    },
                    addCard = { container.ankiExporter.add(it) },
                    takeBackCard = { expression, reading, note -> container.ankiExporter.takeBack(expression, reading, note) },
                    inAnki = { container.wordRepository.inAnki(it) },
                    hasNote = container.ankiExporter::hasNote,
                    starredAmong = { container.wordRepository.starredAmong(it) },
                    saveStar = { expression, reading, starred ->
                        container.wordRepository.setStarred(expression, reading, starred)
                    },
                    ignoredAmong = { container.wordRepository.ignoredAmong(it) },
                    saveIgnored = { expression, reading, ignored ->
                        container.wordRepository.setIgnored(expression, reading, ignored)
                    },
                    learnedAmong = { container.wordRepository.learnedAmong(it) },
                    saveLearned = { expression, reading -> container.wordRepository.markKnown(expression, reading) },
                    saveLearning = { expression, reading -> container.wordRepository.markLearning(expression, reading) },
                    dueInReview = { expression, reading, lookup -> container.panelReview.isDue(expression, reading, lookup) },
                    gradeReview = { expression, reading, gotIt, lookup -> container.panelReview.grade(expression, reading, gotIt, lookup) },
                    undoReview = { container.panelReview.undo(it) },
                    deleteWord = { expression, reading ->
                        container.wordRepository.find(expression, reading)?.let { container.wordRepository.delete(it.id) }
                    },
                    restoreWord = { container.wordRepository.restore(it) },
                    furiganaAmong = { container.wordRepository.furiganaAmong(it) },
                    saveMeaning = { expression, reading, meaning -> container.wordRepository.setGloss(expression, reading, meaning) },
                    saveFurigana = { expression, reading, furigana ->
                        container.wordRepository.setFurigana(expression, reading, furigana)
                    },
                    lookupKanji = { lookup.kanji(it) },
                    say = container::sayWord,
                    readAloud = { container.wordAudio.playSentence(it) },
                    stopSpeaking = { container.wordAudio.stop() },
                    origin = origin,
                    recordScope = container.applicationScope,
                    savedAmong = { words ->
                        words.filter { (expression, reading) -> container.wordRepository.find(expression, reading) != null }
                            .mapTo(HashSet()) { (expression, reading) -> WordRepository.key(expression, reading) }
                    },
                )
            }
        }
    }
}

/** A tap's lookup: what it changed, and the [word] it recorded, to record it again. */
private class CountedLookup(val undo: LookupUndo, val word: LookedUpWord)

/** A change made from the lookup panel that the reader can undo from a snackbar. */
sealed interface PanelChange {
    val expression: String
    val reading: String

    /**
     * "Mark as learned": the word was in Learning or not saved before (a known word offers no such
     * action); [lookup] is what the action's own recording changed, so an undo restores exactly that.
     */
    data class Learned(override val expression: String, override val reading: String, val lookup: LookupUndo? = null) : PanelChange

    /**
     * Forgot or Got it ([gotIt]) for a word due for review, from the panel of [tap]; [undo] takes
     * the review back and tells when the word comes next.
     */
    class Reviewed(
        override val expression: String,
        override val reading: String,
        val gotIt: Boolean,
        val undo: PanelReviewUndo,
        val tap: TapLookup,
    ) : PanelChange

    /** "Remove from Words": the word as it was, with its lookups. */
    class Removed(val deleted: DeletedWord) : PanelChange {
        override val expression get() = deleted.word.expression
        override val reading get() = deleted.word.reading
    }

    /** A card was made from the panel; it can be taken out of Anki again. */
    class SentToAnki(override val expression: String, override val reading: String, val noteId: Long) : PanelChange

    /** "Don't save this lookup": the lookups taken back, in the order they were made; never empty. */
    class NotCounted(val words: List<LookedUpWord>) : PanelChange {
        override val expression get() = words.last().expression
        override val reading get() = words.last().reading
    }
}
