package app.honmani.reader.data.words

import app.honmani.reader.data.HonmaniDatabase
import app.honmani.reader.data.review.ReadDayEntity
import app.honmani.reader.data.review.ReviewCardEntity
import app.honmani.reader.data.review.ReviewSentence
import app.honmani.reader.data.review.ReviewSentences
import app.honmani.reader.lookup.FuriganaOverride
import app.honmani.reader.platform.inWriteTransaction
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/** A lookup in the reader, to be recorded as a saved word. */
data class LookedUpWord(
    val expression: String,
    val reading: String,
    val gloss: String,
    /** The tapped text the word covers, as written in the book. */
    val surface: String,
    val sentence: String,
    /** Where [surface] starts in [sentence]. */
    val surfaceStart: Int,
    val bookId: Long? = null,
    val bookTitle: String? = null,
    val origin: LookupOrigin = LookupOrigin.READER,
    /** ttu's character count before [surface] in the book, if the page measured it. */
    val position: Long? = null,
    /** The page, for a word in a speech bubble. */
    val manga: MangaPlace? = null,
    /** Found in a dictionary of names only: kept, but left out of review, marks and lists, as an ignored word is. */
    val isName: Boolean = false,
)

data class WordCounts(val learning: Int = 0, val starred: Int = 0, val learned: Int = 0, val forAnki: Int = 0)

/**
 * A word removed by [WordRepository.delete], with what went with it: its kept lookups, its review
 * card ([card], null if it had none) and the days it was read ([reads]), so an undo loses nothing.
 */
class DeletedWord(
    val word: WordEntity,
    val lookups: List<WordLookupEntity>,
    val card: ReviewCardEntity? = null,
    val reads: List<ReadDayEntity> = emptyList(),
)

/**
 * What one [WordRepository.record] changed, to take back with [WordRepository.undo]: the word as it
 * was before ([before]; null: the lookup created it), the lookup row and event it added, and the
 * older lookup rows it pushed out of the kept few ([pruned]).
 */
class WordUndo(
    val wordId: Long,
    val key: String,
    val before: WordEntity?,
    val lookupId: Long,
    val eventId: Long,
    val pruned: List<WordLookupEntity>,
)

/** Saved words: every lookup is recorded, words are ranked by [WordScore]. */
class WordRepository(
    private val database: HonmaniDatabase,
    /** The reader called the word known (true) or takes that back: its review card has to follow ([app.honmani.reader.data.review.ReviewRepository.calledKnown]). */
    private val onCalledKnown: suspend (id: Long, known: Boolean) -> Unit = { _, _ -> },
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val dao = database.wordDao()

    /** Words whose furigana the reader corrected, newest lookup first. */
    suspend fun withCorrectedFurigana(): List<WordEntity> = dao.withCorrectedFurigana()

    val learning = dao.observeLearning()

    /** How many lookups were recorded since [from] (epoch milliseconds; null: ever). */
    fun lookupCount(from: Long?): Flow<Int> = if (from == null) dao.countLookups() else dao.countLookupsSince(from)

    /** When words were looked up since [from]. */
    fun lookupTimes(from: Long): Flow<List<Long>> = dao.observeLookupTimesSince(from)

    /** How many lookups were recorded in a library book. */
    fun bookLookupCount(bookId: Long): Flow<Int> = dao.countLookups(bookId)

    /**
     * How many saved words were looked up in a library book. Counted from the kept example
     * lookups, so a word whose lookups in this book were all pruned for newer ones is left out.
     */
    fun bookWordCount(bookId: Long): Flow<Int> = dao.countBookWords(bookId)

    /** Ids of the words looked up in [bookId] (a word looked up in several books is in each). */
    fun bookWordIds(bookId: Long): Flow<Set<Long>> = dao.observeBookWordIds(bookId).map { it.toSet() }

    /** Ids of the books with at least one kept lookup. */
    val lookedUpBookIds: Flow<Set<Long>> = dao.observeLookedUpBookIds().map { it.toSet() }
    val starred = dao.observeStarred()
    val learned = dao.observeLearned()

    /** Every saved word that is not ignored, being learned or learned. */
    val all: Flow<List<WordEntity>> = dao.observeAll()

    /** Every saved word including the ignored ones (for [WordKnowledgeTracker], which leaves them out of its sets). */
    val every: Flow<List<WordEntity>> = dao.observeEvery()

    /** The ignored words ("Ignore word"), by written form. */
    val ignored: Flow<List<WordEntity>> = dao.observeIgnored()

    /** The words of the latest reading session, see [ReadingSession]. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val session: Flow<SessionWords> = dao.observeLookupTimes(ReadingSession.MAX_LOOKUPS)
        .map { ReadingSession.start(it) }
        .distinctUntilChanged()
        .flatMapLatest { start ->
            if (start == null) flowOf(SessionWords(null, emptyList())) else dao.observeLookedUpSince(start).map { SessionWords(start, it) }
        }

    /** Words to suggest for Anki; see [WordDao.observeSuggested]. */
    val forAnki = dao.observeSuggested()

    /** Word counts for the list's tabs. */
    val counts: Flow<WordCounts> =
        combine(dao.countLearning(), dao.countStarred(), dao.countLearned(), dao.countSuggested(), ::WordCounts)

    /** Words added to AnkiDroid as cards. */
    val ankiCards: Flow<Int> = dao.countInAnki()

    suspend fun find(id: Long): WordEntity? = dao.find(id)

    suspend fun find(expression: String, reading: String): WordEntity? = dao.find(expression, reading)

    /** The latest sentences a word was looked up in, newest first. */
    suspend fun latestLookups(wordId: Long): List<WordLookupEntity> =
        dao.observeLookups(wordId, KEPT_LOOKUPS).first()

    /** The last time the word was looked up while reading another sentence than [sentence]; null if it never was. */
    suspend fun metBefore(expression: String, reading: String, sentence: String): EarlierMeeting? =
        dao.find(expression, reading)?.let { EarlierMeeting.of(latestLookups(it.id), sentence) }

    /** The first word with [kanji] in it that was ever looked up; null if there was none. */
    suspend fun firstLookedUpWith(kanji: String): WordEntity? = dao.firstLookedUpWith(kanji)

    /** The sentence of [day] whose looked-up words are all [known] (word ids) by now, with those words; null without one. */
    suspend fun nowReadable(known: Set<Long>, settled: Long, day: LocalDate): Pair<NowReadable, List<WordEntity>>? {
        val picked = NowReadable.pick(NowReadable.all(dao.lookupsSharingASentence(), known, settled), day) ?: return null
        return picked to picked.lookups.mapNotNull { dao.find(it.wordId) }
    }

    /** What to recall of book [bookId], read on [readOn] (ascending), when it is opened [today]. */
    suspend fun welcomeBack(bookId: Long, readOn: List<LocalDate>, today: LocalDate, startOf: (LocalDate) -> Long): WelcomeBack? {
        val from = startOf(readOn.lastOrNull() ?: return null)
        return WelcomeBack.of(readOn, today, dao.lastSentenceOf(bookId, from).orEmpty(), dao.lastWordsOf(bookId, from, WelcomeBack.MAX_WORDS))
    }

    /** Where the word was last looked up; null if never. */
    suspend fun lastLookup(id: Long): WordLookupEntity? = dao.latestLookup(id)

    /** Takes over the reviews of those [ids] that wait for Anki without a card known here; how many. */
    suspend fun reviewHere(ids: List<Long>): Int = ids.chunked(900).sumOf { dao.reviewHere(it) }

    /** Honmani asks the word too; its card in Anki stays known. */
    suspend fun reviewHereToo(id: Long) = dao.reviewHereToo(id)

    suspend fun setAnkiNote(id: Long, noteId: Long?) = dao.setAnkiNote(id, noteId)

    /** Marks many words as in Anki (word id to note id) in one transaction: the lists re-read once. */
    suspend fun setAnkiNotes(notes: Map<Long, Long>) {
        if (notes.isEmpty()) return
        database.inWriteTransaction { for ((id, noteId) in notes) dao.setAnkiNote(id, noteId) }
    }

    /** "expression\u0000reading" keys of the words among [expressions] that are in Anki. */
    suspend fun inAnki(expressions: Collection<String>): Set<String> {
        if (expressions.isEmpty()) return emptySet()
        return dao.inAnki(expressions.distinct()).map { key(it.expression, it.reading) }.toSet()
    }

    fun lookups(wordId: Long) = dao.observeLookups(wordId, KEPT_LOOKUPS)

    /**
     * Records a lookup. Looking the same word up again in the same sentence soon after (a
     * second tap, a correction) does not count again. A learned word looked up is being learned
     * again. Returns what it changed, or null if nothing was saved (a repeat).
     */
    suspend fun record(word: LookedUpWord): WordUndo? {
        val time = now()
        val sentence = cutSentence(word.sentence)
        val start = word.surfaceStart.coerceIn(0, sentence.length)
        val end = (start + word.surface.length).coerceAtMost(sentence.length)
        val gloss = word.gloss.take(MAX_GLOSS_LENGTH)
        return database.inWriteTransaction {
            val existing = dao.find(word.expression, word.reading)
            val lookupsBefore = if (existing == null) emptyList() else dao.allLookups(existing.id)
            val wordId = if (existing == null) {
                dao.insert(
                    WordEntity(
                        expression = word.expression,
                        reading = word.reading,
                        gloss = gloss,
                        lookupCount = 1,
                        firstLookedUpAt = time,
                        lastLookedUpAt = time,
                        rankKey = WordScore.add(null, time),
                        lastSentence = sentence,
                        lastSurfaceStart = start,
                        lastSurfaceEnd = end,
                        lastBookTitle = word.bookTitle,
                        ignored = word.isName,
                    ),
                )
            } else {
                // The same word tapped again in the same sentence within REPEAT_WINDOW_MS counts as
                // one lookup: nothing is saved, including the lookup event, so the statistics count
                // at most one lookup event per hour per word and sentence.
                val latest = dao.latestLookup(existing.id)
                if (latest != null && latest.sentence == sentence && time - latest.lookedUpAt < REPEAT_WINDOW_MS) {
                    return@inWriteTransaction null
                }
                dao.update(
                    existing.copy(
                        // Looked up again: being forgotten, so learned no longer (see WordProgress).
                        status = WordStatus.LEARNING,
                        // The meaning kept for the word stands: the reader may have written it, or a deck brought it.
                        gloss = existing.gloss.ifEmpty { gloss },
                        lookupCount = existing.lookupCount + 1,
                        // A word marked Known or prepared without a lookup has no first lookup yet.
                        firstLookedUpAt = if (existing.firstLookedUpAt == 0L || existing.lookupCount == 0) time else existing.firstLookedUpAt,
                        lastLookedUpAt = time,
                        rankKey = WordScore.add(existing.rankKey, time),
                        lastSentence = sentence,
                        lastSurfaceStart = start,
                        lastSurfaceEnd = end,
                        lastBookTitle = word.bookTitle,
                    ),
                )
                existing.id
            }
            val lookupId = dao.insertLookup(
                WordLookupEntity(
                    wordId = wordId,
                    surface = word.surface,
                    sentence = sentence,
                    surfaceStart = start,
                    surfaceEnd = end,
                    bookId = word.bookId,
                    bookTitle = word.bookTitle,
                    lookedUpAt = time,
                    origin = word.origin,
                    position = word.position?.takeIf { word.bookId != null },
                    manga = word.manga,
                ),
            )
            dao.pruneLookups(wordId, KEPT_LOOKUPS)
            val eventId = dao.insertLookupEvent(LookupEventEntity(lookedUpAt = time, bookId = word.bookId))
            val kept = if (lookupsBefore.isEmpty()) emptySet() else dao.allLookups(wordId).mapTo(HashSet()) { it.id }
            WordUndo(wordId, key(word.expression, word.reading), existing, lookupId, eventId, lookupsBefore.filter { it.id !in kept })
        }
    }

    /** [sentence] cut to [MAX_SENTENCE_LENGTH], not inside a surrogate pair. */
    private fun cutSentence(sentence: String): String = sentence.take(MAX_SENTENCE_LENGTH).let {
        if (it.length < sentence.length && it.isNotEmpty() && it.last().isHighSurrogate()) it.dropLast(1) else it
    }

    /**
     * Takes back what [undo] ([record]'s result) changed: a word the lookup created is deleted;
     * a word it only looked up again gets back the fields a lookup moves (status, count, rank,
     * sentence) and loses the lookup row and event, while a star or an Anki note stay.
     */
    suspend fun undo(undo: WordUndo) {
        database.inWriteTransaction {
            // Every delete leaves its marker, so a sync merge can't bring the lookup back.
            dao.uncountLookupEvent(undo.eventId)
            val before = undo.before
            if (before == null) {
                dao.deleteLookup(undo.lookupId)
                dao.delete(undo.wordId)
                return@inWriteTransaction
            }
            dao.deleteLookup(undo.lookupId)
            if (undo.pruned.isNotEmpty()) dao.insertLookups(undo.pruned)
            val now = dao.find(undo.wordId) ?: return@inWriteTransaction
            dao.update(
                now.copy(
                    status = before.status,
                    gloss = before.gloss,
                    lookupCount = before.lookupCount,
                    firstLookedUpAt = before.firstLookedUpAt,
                    lastLookedUpAt = before.lastLookedUpAt,
                    rankKey = before.rankKey,
                    lastSentence = before.lastSentence,
                    lastSurfaceStart = before.lastSurfaceStart,
                    lastSurfaceEnd = before.lastSurfaceEnd,
                    lastBookTitle = before.lastBookTitle,
                ),
            )
        }
    }

    /**
     * Adds a word to learn before reading a book, with the book's sentence as a lookup of origin
     * [LookupOrigin.PREPARE] (for the review card's front): no lookup is counted, and a word
     * already saved keeps its status. Returns the word's id.
     */
    suspend fun prepare(word: LookedUpWord): Long = database.inWriteTransaction {
        val time = now()
        val sentence = cutSentence(word.sentence)
        val start = word.surfaceStart.coerceIn(0, sentence.length)
        val end = (start + word.surface.length).coerceAtMost(sentence.length)
        val existing = dao.find(word.expression, word.reading)
        val wordId = existing?.id ?: dao.insert(
            WordEntity(
                expression = word.expression,
                reading = word.reading,
                gloss = word.gloss.take(MAX_GLOSS_LENGTH),
                lookupCount = 0,
                firstLookedUpAt = time,
                lastLookedUpAt = time,
                rankKey = WordScore.add(null, time),
                lastSentence = sentence,
                lastSurfaceStart = start,
                lastSurfaceEnd = end,
                lastBookTitle = word.bookTitle,
            ),
        )
        if (sentence.isNotEmpty()) {
            dao.insertLookup(
                WordLookupEntity(
                    wordId = wordId, surface = word.surface, sentence = sentence, surfaceStart = start, surfaceEnd = end,
                    bookId = word.bookId, bookTitle = word.bookTitle, lookedUpAt = time, origin = LookupOrigin.PREPARE,
                ),
            )
            dao.pruneLookups(wordId, KEPT_LOOKUPS)
        }
        wordId
    }

    /** Replaces the meaning kept for the word list and review (a lookup with a meaning of its own overwrites it). */
    suspend fun setGloss(id: Long, gloss: String) = dao.setGloss(id, gloss.take(MAX_GLOSS_LENGTH))

    /** [setGloss] for a saved word by its written form and reading; nothing if it isn't saved. */
    suspend fun setGloss(expression: String, reading: String, gloss: String) {
        dao.find(expression, reading)?.let { setGloss(it.id, gloss) }
    }

    /**
     * Changes a kept sentence of the word, [old] as a review card shows it, to [text] (to shorten a long
     * one, say) in every lookup that has it. False, and nothing changed, when the word is not in [text].
     */
    suspend fun setSentence(id: Long, old: ReviewSentence, text: String): Boolean {
        val new = ReviewSentences.edited(old, cutSentence(text.trim())) ?: return false
        database.inWriteTransaction {
            val word = dao.find(id) ?: return@inWriteTransaction
            for (lookup in dao.allLookups(id)) {
                val shown = ReviewSentences.shown(lookup) ?: continue
                if (shown.text == old.text && shown.start == old.start) dao.setLookupSentence(lookup.id, new.text, new.start, new.end)
            }
            // As it is stored, it can still have the stray marks the card leaves out.
            if (old.text in word.lastSentence) dao.setLastSentence(id, new.text, new.start, new.end)
        }
        return true
    }

    /** Sets the reader's note on the word; blank removes it. Lookups never touch it. */
    suspend fun setNote(id: Long, note: String) = dao.setNote(id, note.trim().take(MAX_NOTE_LENGTH))

    /**
     * Sets the reader's correction of the word's furigana (the stored form of
     * [FuriganaOverride]); blank removes it. A value that does not fit the word is not saved.
     * Lookups never touch it.
     */
    suspend fun setFurigana(id: Long, furigana: String) {
        val word = dao.find(id) ?: return
        val value = furigana.trim()
        if (value.isEmpty() || FuriganaOverride.parse(value, word.expression) != null) dao.setFurigana(id, value)
    }

    /** [setFurigana] for a saved word by its written form and reading; nothing if it isn't saved. */
    suspend fun setFurigana(expression: String, reading: String, furigana: String) {
        dao.find(expression, reading)?.let { setFurigana(it.id, furigana) }
    }

    /** The corrections of these words (expression, reading) that have one, by [key]. */
    suspend fun furiganaAmong(words: Collection<Pair<String, String>>): Map<String, String> =
        words.mapNotNull { (expression, reading) ->
            dao.find(expression, reading)?.furigana?.takeIf { it.isNotEmpty() }?.let { key(expression, reading) to it }
        }.toMap()

    suspend fun setStarred(id: Long, starred: Boolean) = dao.setStarred(id, starred)

    /** Stars or unstars a saved word by its written form and reading; nothing if it isn't saved. */
    suspend fun setStarred(expression: String, reading: String, starred: Boolean) {
        dao.find(expression, reading)?.let { dao.setStarred(it.id, starred) }
    }

    /** Runs [changes] to many words as one: saved in one go, all or none, and the lists follow once. */
    suspend fun <T> together(changes: suspend () -> T): T = database.inWriteTransaction(changes)

    suspend fun setIgnored(id: Long, ignored: Boolean) = dao.setIgnored(id, ignored)

    /** Ignores or un-ignores a saved word by its written form and reading; nothing if it isn't saved. */
    suspend fun setIgnored(expression: String, reading: String, ignored: Boolean) {
        dao.find(expression, reading)?.let { dao.setIgnored(it.id, ignored) }
    }

    /** Which of these words (expression, reading) are ignored, as [key]s. */
    suspend fun ignoredAmong(words: Collection<Pair<String, String>>): Set<String> =
        words.filter { (expression, reading) -> dao.find(expression, reading)?.ignored == true }
            .map { (expression, reading) -> key(expression, reading) }
            .toSet()

    /** Which of these words (expression, reading) are starred, as [key]s. */
    suspend fun starredAmong(words: Collection<Pair<String, String>>): Set<String> =
        words.filter { (expression, reading) -> dao.find(expression, reading)?.starred == true }
            .map { (expression, reading) -> key(expression, reading) }
            .toSet()

    suspend fun markLearned(id: Long) = dao.markLearned(id)

    /** Moves the word to Known because the reader says so, not after a review: it isn't asked again soon. */
    suspend fun markKnown(id: Long): Unit = database.inWriteTransaction {
        dao.markLearned(id)
        onCalledKnown(id, true)
    }

    /** [markKnown] of a saved word by its written form and reading; nothing if it isn't saved. */
    suspend fun markKnown(expression: String, reading: String) {
        dao.find(expression, reading)?.let { markKnown(it.id) }
    }

    /** Which of these words (expression, reading) are known, as [key]s. */
    suspend fun learnedAmong(words: Collection<Pair<String, String>>): Set<String> =
        words.filter { (expression, reading) -> dao.find(expression, reading)?.status == WordStatus.LEARNED }
            .map { (expression, reading) -> key(expression, reading) }
            .toSet()

    suspend fun markLearning(id: Long): Unit = database.inWriteTransaction {
        dao.markLearning(id)
        onCalledKnown(id, false)
    }

    /** Moves a saved word back to Learning by its written form and reading; nothing if it isn't saved. */
    suspend fun markLearning(expression: String, reading: String) {
        dao.find(expression, reading)?.let { markLearning(it.id) }
    }

    /**
     * Deletes a word with its lookups, review card and read days (they go with the word) and
     * returns them, for [restore]; null if it is gone.
     */
    suspend fun delete(id: Long): DeletedWord? = database.inWriteTransaction {
        val word = dao.find(id) ?: return@inWriteTransaction null
        val lookups = dao.allLookups(id)
        val card = database.reviewDao().find(id)
        val reads = dao.readDays(id)
        dao.delete(id)
        DeletedWord(word, lookups, card, reads)
    }

    /**
     * Puts back a word removed by [delete] (undo) with its lookups, review card and read days,
     * unless it has been looked up again since; true if restored.
     */
    suspend fun restore(deleted: DeletedWord): Boolean = database.inWriteTransaction {
        if (dao.find(deleted.word.expression, deleted.word.reading) != null) return@inWriteTransaction false
        dao.insert(deleted.word)
        dao.insertLookups(deleted.lookups)
        // The card's marker goes with it, so a sync merge doesn't delete the card again.
        deleted.card?.let { database.reviewDao().restoreBefore(it) }
        if (deleted.reads.isNotEmpty()) dao.insertReadDays(deleted.reads)
        true
    }

    /**
     * The reader meant another word where [id] was saved: [expression] read [reading] takes its place with its sentences,
     * in which the word now covers [length] characters. It is a new word to learn: the reviews were of the wrong one.
     */
    suspend fun replace(id: Long, expression: String, reading: String, gloss: String, length: Int): Boolean = database.inWriteTransaction {
        val old = delete(id) ?: return@inWriteTransaction false
        fun end(start: Int, sentence: String) = (start + length).coerceAtMost(sentence.length)
        val lookups = old.lookups.map { lookup ->
            val end = end(lookup.surfaceStart, lookup.sentence)
            if (lookup.surfaceStart in 0 until end) lookup.copy(surface = lookup.sentence.substring(lookup.surfaceStart, end), surfaceEnd = end) else lookup
        }
        val known = dao.find(expression, reading)
        if (known != null) {
            dao.insertLookups(lookups.map { it.copy(id = 0, wordId = known.id) })
            return@inWriteTransaction true
        }
        val word = old.word
        // Under a number of its own: what was answered stays with the old one.
        val new = dao.insert(
            word.copy(
                id = 0, expression = expression, reading = reading, gloss = gloss.take(MAX_GLOSS_LENGTH), furigana = "", status = WordStatus.LEARNING, learnedAt = null,
                ankiNoteId = null, scheduler = WordScheduler.HONMANI, lastSurfaceEnd = end(word.lastSurfaceStart, word.lastSentence),
            ),
            byReader = true,
        )
        dao.insertLookups(lookups.map { it.copy(id = 0, wordId = new) })
        true
    }

    companion object {
        /** Identifies a word by written form and reading, as in [inAnki]. */
        fun key(expression: String, reading: String) = "$expression\u0000$reading"

        /** Sentences kept per word; enough for example sentences on cards later. */
        const val KEPT_LOOKUPS = 10
        const val REPEAT_WINDOW_MS = 60L * 60 * 1000
        const val MAX_SENTENCE_LENGTH = 400
        const val MAX_GLOSS_LENGTH = 200

        /** Longest note on a word; the review dialog stops typing here. */
        const val MAX_NOTE_LENGTH = 500
    }
}
