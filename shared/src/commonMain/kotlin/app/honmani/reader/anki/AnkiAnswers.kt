package app.honmani.reader.anki

import app.honmani.reader.data.HonmaniDatabase
import app.honmani.reader.data.decks.DeckCard
import app.honmani.reader.data.decks.DeckStore
import app.honmani.reader.data.decks.DeckText
import app.honmani.reader.data.decks.StudyDeck
import app.honmani.reader.data.review.Grade
import app.honmani.reader.data.review.ReviewLogEntity
import app.honmani.reader.data.review.ReviewRepository
import app.honmani.reader.data.review.ReviewRules
import app.honmani.reader.data.words.WordEntity
import app.honmani.reader.data.words.WordRepository
import app.honmani.reader.data.words.WordScheduler
import app.honmani.reader.platform.KeyValueStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** An Anki that takes answers to its cards from outside (AnkiDroid). */
interface AnkiReviews {
    /** The notes with a card matching Anki's own [search]; throws if Anki did not answer. */
    fun search(search: String): List<AnkiNote>

    /** Answers the first card of [note] as if it had been asked in Anki; false if Anki refused. */
    fun answer(note: Long, grade: Grade): Boolean
}

/** "Share reviews with AnkiDroid" (off by default): about the Anki on this device, so in the device preferences, never backed up. */
class AnkiAnswerSettings(private val preferences: KeyValueStore) {
    private val _on = MutableStateFlow(preferences.getBoolean(KEY_ON, false))
    val on: StateFlow<Boolean> = _on.asStateFlow()

    private val _lastCount = MutableStateFlow(preferences.getInt(KEY_LAST_COUNT, 0))

    /** How many answers Anki took the last time there were any; 0 before the first. */
    val lastCount: StateFlow<Int> = _lastCount.asStateFlow()

    private val _lastCame = MutableStateFlow(preferences.getInt(KEY_LAST_CAME, 0))

    /** How many words came answered from Anki the last time there were any; 0 before the first. */
    val lastCame: StateFlow<Int> = _lastCame.asStateFlow()

    /** The day (since 1970) Anki was last asked for its answers; 0 before the first. */
    internal var fetchedDay: Long
        get() = preferences.getLong(KEY_FETCHED_DAY, 0)
        set(value) = preferences.edit { putLong(KEY_FETCHED_DAY, value) }

    /** Notes Honmani answered in Anki, and those whose answer came from there, each as "day:note": none of them goes back. */
    internal fun sentNotes(): Set<String> = preferences.getStringSet(KEY_SENT, null).orEmpty()
    internal fun cameNotes(): Set<String> = preferences.getStringSet(KEY_CAME, null).orEmpty()

    internal fun addSent(notes: Collection<Long>, day: Long) = add(KEY_SENT, notes, day)
    internal fun addCame(notes: Collection<Long>, day: Long) = add(KEY_CAME, notes, day)

    private fun add(key: String, notes: Collection<Long>, day: Long) {
        if (notes.isEmpty()) return
        val kept = preferences.getStringSet(key, null).orEmpty().filter { (it.substringBefore(':').toLongOrNull() ?: 0) >= day - KEPT_DAYS }
        preferences.edit { putStringSet(key, kept.toSet() + notes.map { mark(day, it) }) }
    }

    /** Answers up to this time were passed on. */
    internal var doneUntil: Long
        get() = preferences.getLong(KEY_DONE_UNTIL, 0)
        set(value) = preferences.edit { putLong(KEY_DONE_UNTIL, value) }

    /** Only answers given after [now] are passed on, and only those of that day and later come back. */
    fun setOn(on: Boolean, now: Long = System.currentTimeMillis()) {
        if (on && !_on.value) {
            doneUntil = now
            fetchedDay = 0
        }
        _on.value = on
        preferences.edit { putBoolean(KEY_ON, on) }
    }

    internal fun sent(count: Int) {
        _lastCount.value = count
        preferences.edit { putInt(KEY_LAST_COUNT, count) }
    }

    internal fun came(count: Int) {
        _lastCame.value = count
        preferences.edit { putInt(KEY_LAST_CAME, count) }
    }

    companion object {
        internal fun mark(day: Long, note: Long) = "$day:$note"

        /** Longer than answers are asked for ([AnkiAnswers.fetch]). */
        private const val KEPT_DAYS = 10L
        private const val KEY_LAST_CAME = "anki_answers_came"
        private const val KEY_FETCHED_DAY = "anki_answers_fetched"
        private const val KEY_SENT = "anki_answers_sent_notes"
        private const val KEY_CAME = "anki_answers_came_notes"
        const val KEY_ON = "anki_answers"
        private const val KEY_DONE_UNTIL = "anki_answers_until"
        private const val KEY_LAST_COUNT = "anki_answers_count"
    }
}

/**
 * Passes the answers given in Honmani on to the same cards in Anki ([send]), so that Anki (and through AnkiWeb the reader's
 * other devices) does not ask them again, and brings those given in Anki here ([fetch]). Only words from an added deck file:
 * its cards have the number of their note in Anki. Answers can't be taken back there, so they wait until Undo is over ([UNDO_MS]).
 */
class AnkiAnswers(
    database: HonmaniDatabase,
    private val decks: DeckStore,
    private val anki: AnkiReviews,
    private val settings: AnkiAnswerSettings,
    private val repository: ReviewRepository,
    private val knownAfterDays: () -> Int = { ReviewRules.DEFAULT_KNOWN_AFTER_DAYS },
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val reviews = database.reviewDao()
    private val words = database.wordDao()
    private val lock = Mutex()

    /** Passes on what is old enough; true if newer answers still wait. Throws if Anki did not answer: those are tried again. */
    suspend fun send(): Boolean = lock.withLock {
        if (!settings.on.value) return@withLock false
        val time = now()
        val until = time - UNDO_MS
        val from = maxOf(settings.doneUntil, time - OLDEST_MS)
        if (until > from) {
            val given = reviews.logsBetween(from, until).groupBy { it.wordId }
            val sent = if (given.isEmpty()) 0 else send(given)
            settings.doneUntil = until
            if (sent > 0) settings.sent(sent)
        }
        reviews.logsBetween(maxOf(until, settings.doneUntil), Long.MAX_VALUE).isNotEmpty()
    }

    /**
     * Brings the answers given in Anki since the last time (a week back at most) to the same words here; how many words.
     * Anki tells only the day of an answer. A word also answered here that day keeps that answer, as one day's memory
     * is asked once. A card Anki is still teaching waits until it is through. Throws if Anki did not answer.
     */
    suspend fun fetch(): Int = lock.withLock {
        if (!settings.on.value) return@withLock 0
        val cards = HashMap<Long, Pair<StudyDeck, DeckCard>>()
        for (deck in decks.all()) for (card in deck.cards) card.ankiNote?.let { cards.putIfAbsent(it, deck to card) }
        if (cards.isEmpty()) return@withLock 0
        val today = repository.today()
        val back = settings.fetchedDay.let { if (it == 0L) 0 else (today - it).coerceIn(0, OLDEST_DAYS).toInt() }
        val sent = settings.sentNotes()
        val came = settings.cameNotes()
        val taken = HashSet<Long>()
        // Newest first: "rated:2" is today and yesterday together, so yesterday is what today did not have.
        val days = (0..back).map { ago ->
            val rated = "rated:${ago + 1}"
            val notes = anki.search("$rated -is:learn").filter { note -> cards[note.id]?.second?.let { note.isOf(it.expression, it.reading) } == true && taken.add(note.id) }
                .filter { mark(today - ago, it.id) !in sent && mark(today - ago, it.id) !in came }
            if (notes.isEmpty()) return@map ago to emptyMap()
            fun with(ease: Int) = anki.search("$rated:$ease").mapTo(HashSet()) { it.id }
            val again = with(1)
            val hard = with(2)
            val easy = with(4)
            val good = with(3)
            ago to notes.associate { (id) ->
                val passed = when (id) {
                    in good -> Grade.GOOD
                    in hard -> Grade.HARD
                    in easy -> Grade.EASY
                    else -> null
                }
                id to listOfNotNull(Grade.AGAIN.takeIf { id in again }, passed)
            }
        }
        var count = 0
        for ((ago, answers) in days.asReversed()) {
            val words = answers.filter { (note, grades) ->
                grades.isNotEmpty() && cards.getValue(note).let { (deck, card) -> repository.recordFromAnki(deck, card, grades, ago, knownAfterDays()) }
            }
            settings.addCame(words.keys, today - ago)
            count += words.size
        }
        settings.fetchedDay = today
        if (count > 0) settings.came(count)
        count
    }

    private suspend fun send(given: Map<Long, List<ReviewLogEntity>>): Int {
        val waiting = HashMap<Long, Pair<WordEntity, List<Grade>>>()
        val studied = decks.all()
        val came = settings.cameNotes()
        for ((wordId, logs) in given) {
            val word = words.find(wordId) ?: continue
            if (word.scheduler != WordScheduler.HONMANI) continue
            val key = WordRepository.key(word.expression, word.reading)
            val note = studied.firstNotNullOfOrNull { deck -> deck.card(key)?.ankiNote } ?: continue
            // An answer that came from Anki does not go back there.
            val grades = logs.filter { mark(repository.dayOf(it.at), note) !in came }.mapNotNull { log -> Grade.entries.firstOrNull { it.value == log.grade } }
            if (grades.isNotEmpty()) waiting[note] = word to grades
        }
        var sent = 0
        for (chunk in waiting.keys.chunked(CHUNK)) {
            val ids = "nid:" + chunk.joinToString(",")
            // Answered in Anki itself today: once is enough. One still being learned there goes on.
            val answered = anki.search("$ids rated:1 -is:learn").mapTo(HashSet()) { it.id }
            for (note in anki.search("$ids -is:suspended")) {
                val (word, grades) = waiting[note.id] ?: continue
                // The number may be another note's, if Anki gave the deck's new ones when it was added.
                if (note.id in answered || !note.isOf(word.expression, word.reading)) continue
                // Kept before it is told: an answer half told must not come back as Anki's own.
                settings.addSent(listOf(note.id), repository.today())
                for (grade in grades.takeLast(MOST_ANSWERS)) if (anki.answer(note.id, grade)) sent++
                if (grades.lastOrNull() == Grade.GOOD) finishLearning(note.id)
            }
        }
        return sent
    }

    /**
     * A new word is passed twice in Honmani, of which only the second is logged, and then waits for days; Anki's learning
     * steps want as many passes before they stop asking on the same day.
     */
    private fun finishLearning(note: Long) {
        repeat(LEARNING_STEPS) {
            if (anki.search("nid:$note is:learn is:due").isEmpty()) return
            anki.answer(note, Grade.GOOD)
        }
    }

    private fun AnkiNote.isOf(expression: String, reading: String): Boolean = fields.any { field ->
        val text = DeckText.plain(field)
        expression in text || (reading.isNotEmpty() && reading in text)
    }

    private fun mark(day: Long, note: Long) = AnkiAnswerSettings.mark(day, note)

    companion object {
        /** As long as an answer can be undone after the review was left. */
        const val UNDO_MS = 10 * 60_000L

        /** Older answers would give Anki a wrong day (it takes them as given now). */
        private const val OLDEST_MS = 2 * 24 * 3_600_000L
        private const val OLDEST_DAYS = 7L
        private const val CHUNK = 100
        private const val MOST_ANSWERS = 4
        private const val LEARNING_STEPS = 2
    }
}
