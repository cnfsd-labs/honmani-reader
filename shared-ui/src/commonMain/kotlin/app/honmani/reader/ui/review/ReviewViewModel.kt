package app.honmani.reader.ui.review

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.honmani.reader.anki.VoiceProblem
import app.honmani.reader.data.decks.DeckExtras
import app.honmani.reader.data.review.Grade
import app.honmani.reader.data.review.ReviewFilter
import app.honmani.reader.data.review.ReviewRepository
import app.honmani.reader.data.review.ReviewScope
import app.honmani.reader.data.review.ReviewSentence
import app.honmani.reader.data.review.ReviewSentences
import app.honmani.reader.data.review.ReviewSession
import app.honmani.reader.data.review.ReviewState
import app.honmani.reader.data.settings.ReviewAutoPlay
import app.honmani.reader.data.settings.ReviewAutoPlayContent
import app.honmani.reader.data.settings.ReviewSettings
import app.honmani.reader.data.settings.ReviewSwipeHint
import app.honmani.reader.data.words.WordRepository
import app.honmani.reader.lookup.FuriganaOverride
import app.honmani.reader.platform.HonmaniLog
import app.honmani.reader.sharedui.platform.HonmaniContainer
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.review_asked_again
import app.honmani.reader.sharedui.resources.review_buried
import app.honmani.reader.sharedui.resources.review_known
import app.honmani.reader.sharedui.resources.review_put_off
import app.honmani.reader.sharedui.resources.review_started_over
import app.honmani.reader.sharedui.resources.review_suspended
import app.honmani.reader.sharedui.resources.word_deleted
import app.honmani.reader.sharedui.resources.word_ignored
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.jetbrains.compose.resources.StringResource

/** The card on screen: the word, what the back shows, and the sentence for the front. */
data class ReviewCardUi(
    val wordId: Long,
    val expression: String,
    val reading: String,
    val gloss: String,
    /** The reader's note, shown on the back only; empty if none. */
    val note: String = "",
    /** The furigana correction (`WordEntity.furigana`); empty if none. */
    val furigana: String = "",
    val sentence: ReviewSentence?,
    /** From the reader's own lookups (it can be edited), not from a deck. */
    val sentenceIsOwn: Boolean = false,
    val isNew: Boolean,
    /** A new word that was passed once and is asked again to be sure. */
    val secondTime: Boolean = false,
    /** In how many days it comes back after "Got it". */
    val nextDays: Int? = null,
    /** A pass brings the card back in this session ([ReviewSession.asksAgain]). */
    val asksAgain: Boolean = false,
    /** How often it was forgotten after it had been learned. */
    val forgotten: Int = 0,
    /** The picture an Anki deck has for the word, shown with the answer. */
    val picture: File? = null,
    /** What the sentence means, if it is a deck's that says so; with the answer. */
    val sentenceMeaning: String = "",
    /** The accent an Anki deck gives, as its downstep. */
    val deckPitch: Int? = null,
    /** [gloss] is an Anki deck's: it stands alone, as the deck teaches it. */
    val deckMeaning: Boolean = false,
    /** The deck's sentence and what it means, where the reader's own stands on the card. */
    val deckSentence: ReviewSentence? = null,
    val deckSentenceMeaning: String = "",
    val deckName: String = "",
    /** The deck's recordings of the word and of the sentence shown. */
    val wordRecording: File? = null,
    val sentenceRecording: File? = null,
) {
    /** The reading to show: the one the furigana correction spells, else the word's own. */
    val shownReading: String
        get() = FuriganaOverride.reading(expression, reading, furigana)
}

/** Which review speaker button is currently speaking or loading speech. */
enum class ReviewSpeaking { NONE, WORD, SENTENCE }

data class ReviewUiState(
    val loading: Boolean = true,
    val card: ReviewCardUi? = null,
    val revealed: Boolean = false,
    val remaining: Int = 0,
    /** New words among them. */
    val remainingNew: Int = 0,
    /** Cards that were asked already and come again. */
    val remainingAgain: Int = 0,
    val canUndo: Boolean = false,
    /** The action Undo would take back ([ReviewSession.lastAction]). */
    val lastAction: Long? = null,
    val forgotten: Int = 0,
    val remembered: Int = 0,
    /** Settings: the front shows the sentence (when the word has one) rather than the word alone. */
    val showSentence: Boolean = true,
    /** Settings: the card shows the speaker buttons. */
    val speakers: Boolean = true,
    /** Settings: allow swiping Forgot / Got it on the front of a card without revealing it first. */
    val swipeBeforeReveal: Boolean = false,
    /** Which audio clip is currently speaking in review, so the active button can offer Stop. */
    val speaking: ReviewSpeaking = ReviewSpeaking.NONE,
    /** The "swipe to answer" line shows under a revealed card ([ReviewSwipeHint]). */
    val swipeHint: Boolean = false,
    /** Steps taken in this session that stand ([ReviewSession.done]). */
    val done: Int = 0,
    /** Words this session moved to Known, in order. */
    val newlyKnown: List<String> = emptyList(),
    /** How many words were forgotten at least once in this session. */
    val wordsForgotten: Int = 0,
    /** Words forgotten at least once today, in order; known at the end of the session. */
    val missed: List<MissedWord> = emptyList(),
    /** Estimated time on this session's answers, milliseconds. */
    val millis: Long = 0,
    /** Once finished: due cards the daily limit keeps for later (0 under a chip or without a limit). */
    val heldBack: Int = 0,
    /** Once a group, book or deck is finished: the cards still due today outside of it. */
    val dueToday: Int = 0,
    /** Settings: the word is to be heard before the answer shows, so its button is there on the front too. */
    val listenFirst: Boolean = false,
    /** Once finished: the reviews a session tomorrow opens with; null before the end. */
    val tomorrow: Int? = null,
    /** Once finished: the words answered today, if there were more than those of this session. */
    val today: Int = 0,
) {
    /** How far the session is, 0..1: the steps taken over those plus the cards left (an Again adds one). */
    val progress: Float
        get() = sessionProgress(done, remaining)

    /** Reviews not asked yet in this session. */
    val remainingDue: Int get() = (remaining - remainingNew - remainingAgain).coerceAtLeast(0)
}

/** A word forgotten today, for its end ("Worth another look"). */
data class MissedWord(val expression: String, val reading: String, val gloss: String)

/** [done] steps over [done] plus [remaining] cards; 0 for an empty session. Only grows as cards are answered. */
fun sessionProgress(done: Int, remaining: Int): Float =
    if (done + remaining <= 0) 0f else done.toFloat() / (done + remaining)

/** An answer the screen should let the reader feel (and, if switched on, hear); [finished] when it was the session's last card. */
data class ReviewCue(val gotIt: Boolean, val finished: Boolean, val swiped: Boolean = false)

/** A line for the snackbar; an [action] (the one it names) adds the Undo button, which takes back only that one. */
class ReviewNotice(val message: StringResource, val word: String, val action: Long? = null) {
    val undoable: Boolean get() = action != null
}

/** No sound (the default where there is no player). */
object NoReviewAudio : ReviewAudio {
    override suspend fun word(text: String, phoneOnly: Boolean): VoiceProblem? = null

    override suspend fun sentence(text: String, bookId: Long?, bookTitle: String?): VoiceProblem? = null

    override fun stop(reason: String) = Unit

    override fun stopOwn(reason: String) = Unit
}

/** One review session: the queue from [ReviewSession], the card on screen, and what a tap does. */
class ReviewViewModel(
    private val reviews: ReviewRepository,
    private val words: WordRepository,
    private val settings: ReviewSettings,
    /** The words the session takes (the Review card's chip); null: due cards, then new ones. */
    private val filter: suspend () -> ReviewFilter? = { null },
    /** False for the Reviews only chip: the session holds due cards and no new ones. */
    private val withNew: () -> Boolean = { true },
    /** What the speaker buttons play. */
    private val audio: ReviewAudio = NoReviewAudio,
    /** True while the phone's ringer is on: auto-play stays silent on a phone set to vibrate or silent. */
    private val ringerNormal: () -> Boolean = { true },
    /** When the swipe hint shows; null: never. */
    private val swipeHint: ReviewSwipeHint? = null,
    /** What the Anki decks have for a word (its expression and reading). */
    private val extras: suspend (String, String) -> DeckExtras? = { _, _ -> null },
    /** A person's recording of a word (as written, and its reading), when no deck has one; the last: whether the network may be asked. */
    private val recordingOf: suspend (String, String, Boolean) -> File? = { _, _, _ -> null },
) : ViewModel() {
    private val _state = MutableStateFlow(initialState())
    val state: StateFlow<ReviewUiState> = _state.asStateFlow()

    private val _notices = Channel<ReviewNotice>(Channel.BUFFERED)
    val notices: Flow<ReviewNotice> = _notices.receiveAsFlow()

    private val _voiceProblems = Channel<VoiceProblem>(Channel.BUFFERED)

    /** Why a speaker button press made no sound (the screen says it). */
    val voiceProblems: Flow<VoiceProblem> = _voiceProblems.receiveAsFlow()

    private val _cues = Channel<ReviewCue>(Channel.BUFFERED)
    val cues: Flow<ReviewCue> = _cues.receiveAsFlow()

    // The session isn't thread safe: one action at a time.
    private val lock = Mutex()
    private var session: ReviewSession? = null

    /** The session that was left last and when, for Undo in the next one. */
    private var left: Pair<ReviewSession, Long>? = null

    /** When the review was left for the book or manga of its card: it goes on there after a short look ([waitForBook]). */
    private var waitsSince: Long? = null

    /** The session follows the daily limit (no chip): its end can tell what the limit kept back. */
    private var limited = false

    /** Counts the fronts shown; an action carries the count from when it was asked for. */
    private var showing = 0L

    init {
        // The buttons follow the settings at once, so coming back from Settings agrees with the auto-play gate.
        viewModelScope.launch {
            combine(settings.showSentence, settings.speakers, settings.swipeBeforeReveal) { sentence, speakers, swipeBefore ->
                Triple(sentence, speakers, swipeBefore)
            }.collect { (sentence, speakers, swipeBefore) ->
                _state.update { it.copy(showSentence = sentence, speakers = speakers, swipeBeforeReveal = swipeBefore) }
            }
        }
        viewModelScope.launch {
            audio.playing.collect { isPlaying ->
                if (!isPlaying && audioJob?.isActive != true) {
                    _state.update { if (it.speaking == ReviewSpeaking.NONE) it else it.copy(speaking = ReviewSpeaking.NONE) }
                }
            }
        }
    }

    private fun initialState() = ReviewUiState(
        showSentence = settings.showSentence.value,
        speakers = settings.speakers.value,
        swipeBeforeReveal = settings.swipeBeforeReveal.value,
        swipeHint = swipeHint?.shown == true,
        listenFirst = settings.autoPlay.value == ReviewAutoPlay.ON_SHOW,
    )

    /** Builds a fresh queue. */
    fun start() {
        viewModelScope.launch {
            lock.withLock { startLocked() }
        }
    }

    /** Starts a session when none is active; a rotation keeps the current card, undo stack and counts. */
    fun startIfNeeded() {
        // Taken at once, not when the lock is free: a later visit to the book sets its own.
        val waited = waitsSince?.let { System.currentTimeMillis() - it }
        waitsSince = null
        viewModelScope.launch {
            lock.withLock {
                val active = session
                // The word may have been answered in the book meanwhile.
                val stands = waited == null || waited < WAIT_FOR_BOOK_MS && active?.current?.let { reviews.card(it.word.id) == it.card } == true
                if (active != null && stands) return@withLock
                if (active != null) left = active to System.currentTimeMillis() - (waited ?: 0)
                startLocked()
            }
        }
    }

    /** The place of the current card is opened: the card stays as it is until the reader is back. */
    fun waitForBook() {
        waitsSince = System.currentTimeMillis()
    }

    /** Ends the current session when the review screen actually closes (not on a config change). */
    fun endSession() {
        stopAudio("closed")
        if (waitsSince != null) return
        viewModelScope.launch {
            lock.withLock {
                session?.let { left = it to System.currentTimeMillis() }
                session = null
                shownWordId = null
                autoPlayed.clear()
                _state.value = initialState()
            }
        }
    }

    private suspend fun startLocked(today: Boolean = false) {
        _state.value = initialState()
        val next = ReviewSession(
            reviews, words, settings.newPerDay.value, settings.knownAfterDays.value, settings.reviewsPerDay.value, newTwice = settings.newTwice.value,
        )
        val chosen = if (today) null else filter()
        next.start(chosen, today || withNew())
        left?.let { (before, at) ->
            next.follow(
                before,
                undo = System.currentTimeMillis() - at < UNDO_AFTER_LEAVING_MS,
                // Left halfway, the rest is no second session.
                goOn = limited && chosen == null && before.current != null && reviews.daysUntil(at) == 0,
            )
        }
        left = null
        limited = chosen == null
        session = next
        publish(next, restart = true)
    }

    /** A new session of up to [MORE_CARDS] of the due cards the daily limit kept back (the finished screen's button). */
    fun reviewMore() {
        viewModelScope.launch {
            lock.withLock {
                val active = session ?: return@withLock
                if (active.current != null || _state.value.heldBack == 0) return@withLock
                _state.value = initialState()
                val next = ReviewSession(
                    reviews, words, settings.newPerDay.value, settings.knownAfterDays.value, settings.reviewsPerDay.value, newTwice = settings.newTwice.value,
                )
                next.startMore(MORE_CARDS)
                session = next
                publish(next, restart = true)
            }
        }
    }

    /** After a group, book or deck: what else is due today, as a session of its own (the finished screen's button). */
    fun reviewToday() {
        viewModelScope.launch {
            lock.withLock {
                val active = session ?: return@withLock
                if (active.current != null || _state.value.dueToday == 0) return@withLock
                startLocked(today = true)
            }
        }
    }

    fun reveal() {
        if (_state.value.card == null) return
        _state.update { it.copy(revealed = true) }
        autoPlay(AutoTrigger.REVEAL, _state.value)
    }

    fun answer(grade: Grade, swiped: Boolean = false) =
        act(answered = true, gotIt = grade != Grade.AGAIN, swiped = swiped) { it.answer(grade) }

    fun forgot(swiped: Boolean = false) = answer(Grade.AGAIN, swiped)

    /** A card was answered with a swipe (the answer itself comes through [forgot] or [gotIt]): the hint goes. */
    fun swiped() {
        swipeHint?.swiped()
        _state.update { it.copy(swipeHint = false) }
    }

    fun gotIt(swiped: Boolean = false) = answer(Grade.GOOD, swiped)

    fun bury() = act(Res.string.review_buried) { it.bury() }

    fun askOn(day: LocalDate) = act(Res.string.review_put_off) { it.askOn(day) }

    fun startOver() = act(Res.string.review_started_over) { it.startOver() }

    fun suspend() = act(Res.string.review_suspended) { it.suspend() }

    fun markKnown() = act(Res.string.review_known) { it.markKnown() }

    fun reviewNow() = act(Res.string.review_asked_again) { it.reviewNow() }

    fun remove() = act(Res.string.word_deleted) { it.removeWord() }

    fun ignore() = act(Res.string.word_ignored) { it.ignoreWord() }

    fun editMeaning(gloss: String) = act(keepRevealed = true) { it.editMeaning(gloss) }

    fun editSentence(old: ReviewSentence, text: String) = act(keepRevealed = true) { it.editSentence(old, text) }

    fun editNote(note: String) = act(keepRevealed = true) { it.editNote(note) }

    fun editFurigana(furigana: String) = act(keepRevealed = true) { it.editFurigana(furigana) }

    /** Takes back the last action; with an [action] (a snackbar's) only if that one is still the last. */
    fun undo(action: Long? = null) = act(staleOk = true) { it.undo(action) }

    // One job at a time: a recording that is still being made never plays over the next card.
    private var audioJob: Job? = null

    /** The word's speaker button: says the reading as corrected by the reader's furigana (or stops if already speaking it). */
    fun speakWord() {
        if (_state.value.speaking == ReviewSpeaking.WORD) {
            stopAudio("button")
            return
        }
        val card = _state.value.card ?: return
        val text = card.shownReading.ifBlank { card.expression }
        playing(ReviewSpeaking.WORD) { recorded(card.wordRecording ?: recordingOf(card.expression, text, true)) { audio.word(text) } }
    }

    /** The sentence's speaker button (only shown when the card shows a sentence; stops if already speaking it). */
    fun speakSentence() {
        if (_state.value.speaking == ReviewSpeaking.SENTENCE) {
            stopAudio("button")
            return
        }
        val state = _state.value
        val sentence = state.card?.sentence?.takeIf { state.showSentence || state.revealed } ?: return
        playing(ReviewSpeaking.SENTENCE) { recorded(state.card.sentenceRecording) { audio.sentence(sentence.text, sentence.bookId, sentence.bookTitle) } }
    }

    /** Plays the deck's [recording]; without one that plays, the [voice]. */
    private suspend fun recorded(recording: File?, voice: suspend () -> VoiceProblem?): VoiceProblem? =
        if (recording != null && audio.recording(recording) == null) null else voice()

    private fun playing(kind: ReviewSpeaking, play: suspend () -> VoiceProblem?) {
        beginSound(kind)
        audioJob = viewModelScope.launch {
            val problem = play()
            if (problem != null) {
                _state.update { it.copy(speaking = ReviewSpeaking.NONE) }
                _voiceProblems.send(problem)
            } else if (!audio.playing.value) {
                _state.update { it.copy(speaking = ReviewSpeaking.NONE) }
            }
        }
    }

    // Whether review has started a sound since it last stopped one. The player is shared with the lookup panel, so
    // review stops it only for a sound of its own, never one the panel started.
    private var reviewSound = false

    /** A new review sound replaces the one review made before, even while that is still being recorded. */
    private fun beginSound(kind: ReviewSpeaking) {
        stopOwnAudio("replaced")
        reviewSound = true
        _state.update { it.copy(speaking = kind) }
    }

    /** Ends review's own sound, if any; the panel's sound is left alone. */
    private fun stopOwnAudio(reason: String) {
        audioJob?.cancel()
        audioJob = null
        if (reviewSound) audio.stopOwn(reason)
        reviewSound = false
        _state.update { if (it.speaking == ReviewSpeaking.NONE) it else it.copy(speaking = ReviewSpeaking.NONE) }
    }

    private enum class AutoTrigger { SHOW, REVEAL }

    // What auto-play has already said, per card and trigger. It outlives start(), which the screen calls again after a
    // rotation, so turning the phone or editing a card never says it twice.
    private val autoPlayed = mutableSetOf<Pair<Long, AutoTrigger>>()
    private var shownWordId: Long? = null

    /** Says the card by itself when the setting asks for [trigger]: once per card and trigger, the phone's voice only. */
    private fun autoPlay(trigger: AutoTrigger, state: ReviewUiState) {
        val card = state.card ?: return
        val wanted = when (settings.autoPlay.value) {
            ReviewAutoPlay.OFF -> return
            ReviewAutoPlay.ON_REVEAL -> AutoTrigger.REVEAL
            ReviewAutoPlay.ON_SHOW -> AutoTrigger.SHOW
        }
        if (wanted != trigger || !settings.speakers.value) return
        if (!autoPlayed.add(card.wordId to trigger)) return
        if (!ringerNormal()) {
            HonmaniLog.d(AUDIO_TAG, "auto skipped ringer")
            return
        }
        val sentence = card.sentence?.takeIf { state.showSentence || trigger == AutoTrigger.REVEAL }
        val text = card.shownReading.ifBlank { card.expression }
        // A card with no sentence on show still has its word to say.
        val content = settings.autoPlayContent.value
        val sayWord = content != ReviewAutoPlayContent.SENTENCE || sentence == null
        beginSound(if (sayWord) ReviewSpeaking.WORD else ReviewSpeaking.SENTENCE)
        // A failed auto-play only goes to the log; the reader didn't ask for it.
        audioJob = viewModelScope.launch {
            suspend fun saySentence() = recorded(card.sentenceRecording) { audio.sentence(sentence!!.text, sentence.bookId, sentence.bookTitle) }
            // What plays by itself asks nobody.
            suspend fun sayWord() = recorded(card.wordRecording ?: recordingOf(card.expression, text, false)) { audio.word(text, phoneOnly = true) }
            var problem = if (sayWord) sayWord() else saySentence()
            if (problem == null && content == ReviewAutoPlayContent.BOTH && sentence != null) {
                audio.playing.first { !it }
                delay(BETWEEN_SOUNDS_MS)
                _state.update { it.copy(speaking = ReviewSpeaking.SENTENCE) }
                problem = saySentence()
            }
            if (problem != null) {
                HonmaniLog.w(AUDIO_TAG, "auto-play failed: $problem")
                _state.update { it.copy(speaking = ReviewSpeaking.NONE) }
            } else if (!audio.playing.value) {
                _state.update { it.copy(speaking = ReviewSpeaking.NONE) }
            }
        }
    }

    /** Stops every sound and any recording on its way: the app went to the background or the screen closed. */
    fun stopAudio(reason: String) {
        audioJob?.cancel()
        audioJob = null
        reviewSound = false
        audio.stop(reason)
        _state.update { if (it.speaking == ReviewSpeaking.NONE) it else it.copy(speaking = ReviewSpeaking.NONE) }
    }

    override fun onCleared() = stopAudio("cleared")

    /**
     * Runs [action] on the session. An action meant for the card on screen when it was asked for is
     * dropped if another card (or the same one again) has been shown since: a quick double tap grades
     * one card, not the next one unseen. [staleOk] for Undo, which never targets the card.
     */
    private fun act(notice: StringResource? = null, keepRevealed: Boolean = false, answered: Boolean = false, gotIt: Boolean = true, swiped: Boolean = false, staleOk: Boolean = false, action: suspend (ReviewSession) -> Any?) {
        val asked = showing
        viewModelScope.launch {
            lock.withLock {
                val active = session ?: return@withLock
                if (!staleOk && asked != showing) return@withLock
                val word = active.current?.word?.expression.orEmpty()
                val before = active.lastAction
                val result = action(active)
                val recorded = answered && result == true
                // A refused answer (database write failed) leaves the card revealed in place.
                if (answered && !recorded) return@withLock
                // Counted before the finished state is published, so anything that sees it sees the count.
                if (recorded && active.current == null) swipeHint?.sessionFinished()
                publish(active, keepRevealed)
                if (recorded) _cues.send(ReviewCue(gotIt, finished = active.current == null, swiped = swiped))
                val done = active.lastAction.takeIf { it != before }
                if (notice != null && word.isNotEmpty()) _notices.send(ReviewNotice(notice, word, done))
            }
        }
    }

    private suspend fun publish(active: ReviewSession, keepRevealed: Boolean = false, restart: Boolean = false) {
        // An edit keeps the card (and its sound); an answer or an undo shows another front.
        // The same card again after an edit or a restart of the screen is not a new showing.
        val sameCard = active.current?.word?.id == shownWordId && (keepRevealed || restart)
        if (!keepRevealed && !sameCard) stopOwnAudio("card")
        val item = active.current
        val card = item?.let {
            val lookups = words.latestLookups(it.word.id)
            val deck = extras(it.word.expression, it.word.reading)
            val ofDeck = deck?.card?.let { card -> ReviewSentences.shown(ReviewSentence(card.sentence, card.start, card.end, null, deck.deck)) }
            // The reader's own sentence first; the deck's when there is none.
            val own = ReviewSentences.pick(it.word, lookups, it.card.reps)
            val sentence = own ?: ofDeck
            val decksOwn = deck != null && ofDeck != null && sentence?.text == ofDeck.text
            ReviewCardUi(
                wordId = it.word.id,
                expression = it.word.expression,
                reading = it.word.reading,
                gloss = it.word.gloss,
                note = it.word.note,
                furigana = it.word.furigana,
                sentence = sentence,
                sentenceIsOwn = own != null,
                isNew = it.card.state == ReviewState.NEW,
                secondTime = active.secondTime,
                nextDays = reviews.daysAfterPass(it.card),
                asksAgain = active.asksAgain,
                forgotten = it.card.lapses,
                picture = deck?.picture,
                sentenceMeaning = if (decksOwn) deck.card.sentenceMeaning else "",
                deckPitch = deck?.card?.pitch,
                deckMeaning = deck != null && it.word.gloss == deck.card.gloss.take(WordRepository.MAX_GLOSS_LENGTH),
                deckSentence = ofDeck?.takeIf { own != null && !decksOwn },
                deckSentenceMeaning = if (own != null && !decksOwn) deck?.card?.sentenceMeaning.orEmpty() else "",
                deckName = deck?.deck.orEmpty(),
                wordRecording = deck?.wordAudio,
                sentenceRecording = if (decksOwn) deck.sentenceAudio else null,
            )
        }
        if (!sameCard) autoPlayed.clear()
        shownWordId = card?.wordId
        // The end of the session tells what comes next: tomorrow's reviews and what the limit kept back.
        val perDay = settings.reviewsPerDay.value
        val heldBack = if (card == null && limited) reviews.heldBackToday(perDay) else 0
        val dueToday = if (card == null && !limited) reviews.dueCountToday(perDay) else 0
        val tomorrow = if (card == null) reviews.dueTomorrow(perDay) else null
        val today = if (card == null) reviews.wordsReviewedToday().takeIf { it > active.wordsAnswered } ?: 0 else 0
        // A review done in two goes ends with the words of both.
        val missed = if (card == null) reviews.forgottenToday() else emptyList()
        if (!keepRevealed) showing++
        val shown = _state.value.let {
            it.copy(
                loading = false,
                card = card,
                // The front of a card: a new one, or the same one after an undo.
                revealed = keepRevealed && it.revealed,
                remaining = active.remaining,
                remainingNew = active.remainingNew,
                remainingAgain = active.remainingAgain,
                canUndo = active.canUndo,
                lastAction = active.lastAction,
                forgotten = active.forgotten,
                wordsForgotten = active.missed.size,
                remembered = active.remembered,
                done = active.done,
                newlyKnown = active.newlyKnown,
                missed = missed.map { word ->
                    MissedWord(word.expression, FuriganaOverride.reading(word.expression, word.reading, word.furigana), word.gloss)
                },
                // With the words of the whole day goes their time.
                millis = if (today > 0) maxOf(active.millis, reviews.millisToday()) else active.millis,
                heldBack = heldBack,
                dueToday = dueToday,
                tomorrow = tomorrow,
                today = today,
            )
        }
        // The sound is asked for before the card shows, so whoever sees the card knows the sound is on its way.
        if (!keepRevealed) autoPlay(AutoTrigger.SHOW, shown)
        _state.value = shown
    }

    companion object {
        /** So long a look into the book may take for the review to come back by itself. */
        const val WAIT_FOR_BOOK_MS = 10 * 60_000L

        /** So long after leaving, its last answers can still be taken back in the next session. */
        private const val UNDO_AFTER_LEAVING_MS = 10 * 60_000L

        /** Between the word and its sentence, played one after the other. */
        private const val BETWEEN_SOUNDS_MS = 300L

        private const val AUDIO_TAG = "ReviewAudio"

        /** How many held-back cards "Review more" takes at a time: a short extra session, not the whole backlog. */
        const val MORE_CARDS = 20

        fun factory(container: HonmaniContainer) = viewModelFactory {
            initializer {
                ReviewViewModel(
                    container.reviewRepository,
                    container.wordRepository,
                    container.reviewSettings,
                    filter = { container.reviewFilter(container.reviewScope.value) },
                    withNew = { container.reviewScope.value != ReviewScope.DueOnly },
                    audio = WordAudioReview(container.wordAudio) { id, title, text -> container.sentenceClip(id, title, text) },
                    ringerNormal = container::mayPlayByItself,
                    swipeHint = container.reviewSwipeHint,
                    extras = container.deckStore::extras,
                    recordingOf = container.wordRecordings::find,
                )
            }
        }
    }
}
