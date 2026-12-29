package app.honmani.reader.anki

import app.honmani.reader.data.HonmaniDatabase
import app.honmani.reader.data.decks.DeckStore
import app.honmani.reader.data.decks.DeckText
import app.honmani.reader.data.review.Grade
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

/** "Pass reviews on to AnkiDroid" (off by default): about the Anki on this device, so in the device preferences, never backed up. */
class AnkiAnswerSettings(private val preferences: KeyValueStore) {
    private val _on = MutableStateFlow(preferences.getBoolean(KEY_ON, false))
    val on: StateFlow<Boolean> = _on.asStateFlow()

    private val _lastCount = MutableStateFlow(preferences.getInt(KEY_LAST_COUNT, 0))

    /** How many answers Anki took the last time there were any; 0 before the first. */
    val lastCount: StateFlow<Int> = _lastCount.asStateFlow()

    /** Answers up to this time were passed on. */
    internal var doneUntil: Long
        get() = preferences.getLong(KEY_DONE_UNTIL, 0)
        set(value) = preferences.edit { putLong(KEY_DONE_UNTIL, value) }

    /** Only answers given after [now] are passed on. */
    fun setOn(on: Boolean, now: Long = System.currentTimeMillis()) {
        if (on && !_on.value) doneUntil = now
        _on.value = on
        preferences.edit { putBoolean(KEY_ON, on) }
    }

    internal fun sent(count: Int) {
        _lastCount.value = count
        preferences.edit { putInt(KEY_LAST_COUNT, count) }
    }

    companion object {
        const val KEY_ON = "anki_answers"
        private const val KEY_DONE_UNTIL = "anki_answers_until"
        private const val KEY_LAST_COUNT = "anki_answers_count"
    }
}

/**
 * Passes the answers given in Honmani on to the same cards in Anki, so that Anki (and through AnkiWeb the reader's other
 * devices) does not ask them again. Only words from an added deck file: its cards have the number of their note in Anki.
 * Answers can't be taken back there, so they wait until Undo is over ([UNDO_MS]).
 */
class AnkiAnswers(
    database: HonmaniDatabase,
    private val decks: DeckStore,
    private val anki: AnkiReviews,
    private val settings: AnkiAnswerSettings,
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
            val sent = if (given.isEmpty()) 0 else send(given.mapValues { (_, logs) -> logs.mapNotNull { log -> Grade.entries.firstOrNull { it.value == log.grade } } })
            settings.doneUntil = until
            if (sent > 0) settings.sent(sent)
        }
        reviews.logsBetween(maxOf(until, settings.doneUntil), Long.MAX_VALUE).isNotEmpty()
    }

    private suspend fun send(given: Map<Long, List<Grade>>): Int {
        val waiting = HashMap<Long, Pair<WordEntity, List<Grade>>>()
        val studied = decks.all()
        for ((wordId, grades) in given) {
            val word = words.find(wordId) ?: continue
            if (word.scheduler != WordScheduler.HONMANI) continue
            val key = WordRepository.key(word.expression, word.reading)
            val note = studied.firstNotNullOfOrNull { deck -> deck.card(key)?.ankiNote } ?: continue
            waiting[note] = word to grades
        }
        var sent = 0
        for (chunk in waiting.keys.chunked(CHUNK)) {
            val ids = "nid:" + chunk.joinToString(",")
            // Answered in Anki itself today: once is enough. One still being learned there goes on.
            val answered = anki.search("$ids rated:1 -is:learn").mapTo(HashSet()) { it.id }
            for (note in anki.search("$ids -is:suspended")) {
                val (word, grades) = waiting[note.id] ?: continue
                // The number may be another note's, if Anki gave the deck's new ones when it was added.
                if (note.id in answered || !note.isOf(word)) continue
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

    private fun AnkiNote.isOf(word: WordEntity): Boolean = fields.any { field ->
        val text = DeckText.plain(field)
        word.expression in text || (word.reading.isNotEmpty() && word.reading in text)
    }

    companion object {
        /** As long as an answer can be undone after the review was left. */
        const val UNDO_MS = 10 * 60_000L

        /** Older answers would give Anki a wrong day (it takes them as given now). */
        private const val OLDEST_MS = 2 * 24 * 3_600_000L
        private const val CHUNK = 100
        private const val MOST_ANSWERS = 4
        private const val LEARNING_STEPS = 2
    }
}
