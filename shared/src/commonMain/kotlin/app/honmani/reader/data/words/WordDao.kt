package app.honmani.reader.data.words

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import app.honmani.reader.data.merge.SyncKeys
import app.honmani.reader.data.merge.TombstoneWriter
import app.honmani.reader.data.merge.UpdateClock
import app.honmani.reader.data.review.ReadDayEntity
import app.honmani.reader.data.stats.TopLookup
import kotlinx.coroutines.flow.Flow

data class WordKey(val expression: String, val reading: String, val status: WordStatus)

@Dao
interface WordDao : TombstoneWriter {
    /** Words being learned, highest score first. */
    @Query("SELECT * FROM word WHERE status = 'LEARNING' AND ignored = 0 ORDER BY rank_key DESC, id DESC")
    fun observeLearning(): Flow<List<WordEntity>>

    @Query("SELECT * FROM word WHERE starred = 1 AND ignored = 0 ORDER BY rank_key DESC, id DESC")
    fun observeStarred(): Flow<List<WordEntity>>

    @Query("SELECT COUNT(*) FROM word WHERE status = 'LEARNED' AND ignored = 0")
    fun observeLearnedCount(): Flow<Int>

    @Query("SELECT * FROM word WHERE status = 'LEARNED' AND ignored = 0 ORDER BY expression, reading")
    fun observeLearned(): Flow<List<WordEntity>>

    /** Every word that is not ignored, learning ones first: one query, so a word moving between the two lists is never in both. */
    @Query("SELECT * FROM word WHERE ignored = 0 ORDER BY status = 'LEARNED', CASE WHEN status = 'LEARNED' THEN expression END, CASE WHEN status = 'LEARNED' THEN reading END, rank_key DESC, id DESC")
    fun observeAll(): Flow<List<WordEntity>>

    /**
     * Words looked up for the first time from [from] until before [until] (epoch ms), ignored ones
     * left out, and prepared ones never looked up (no lookup count) too.
     */
    @Query("SELECT COUNT(*) FROM word WHERE ignored = 0 AND lookup_count > 0 AND first_looked_up_at >= :from AND first_looked_up_at < :until")
    fun observeNewWordCount(from: Long, until: Long): Flow<Int>

    /** Words made Known by hand or by review in [from, until) (bulk marks have no date); ignored ones left out. */
    @Query("SELECT COUNT(*) FROM word WHERE ignored = 0 AND status = 'LEARNED' AND learned_at >= :from AND learned_at < :until")
    fun observeLearnedCount(from: Long, until: Long): Flow<Int>

    /**
     * The word looked up most often from [from] until before [until]. Counts the kept lookups, which
     * stop at [WordRepository.KEPT_LOOKUPS] per word, so busy words can tie: then the one with more
     * lookups in all wins, then the latest. Prepared words ([LookupOrigin.PREPARE]) are no lookups.
     */
    @Query(
        "SELECT word.expression AS expression, word.reading AS reading, COUNT(*) AS count FROM word_lookup " +
            "JOIN word ON word.id = word_lookup.word_id " +
            "WHERE word.ignored = 0 AND word_lookup.origin != 'PREPARE' " +
            "AND word_lookup.looked_up_at >= :from AND word_lookup.looked_up_at < :until " +
            "GROUP BY word_lookup.word_id ORDER BY count DESC, word.lookup_count DESC, MAX(word_lookup.looked_up_at) DESC LIMIT 1",
    )
    fun observeTopLookup(from: Long, until: Long): Flow<TopLookup?>

    /** What identifies each word, the ignored ones too. */
    @Query("SELECT expression, reading, status FROM word")
    suspend fun wordKeys(): List<WordKey>

    @Query("SELECT expression, reading, status FROM word")
    fun observeWordKeys(): Flow<List<WordKey>>

    /** [observeWordKeys] of the words being learned in Honmani that no review was answered for yet. */
    @Query(
        "SELECT w.expression, w.reading, w.status FROM word w WHERE w.status = 'LEARNING' AND w.scheduler = 'HONMANI' " +
            "AND NOT EXISTS (SELECT 1 FROM review_card c WHERE c.word_id = w.id AND c.state != 'NEW')",
    )
    fun observeUnansweredKeys(): Flow<List<WordKey>>

    /** Of those, the words with a new card that a session at [now] would ask. */
    @Query(
        "SELECT w.expression, w.reading, w.status FROM review_card c JOIN word w ON w.id = c.word_id " +
            "WHERE c.state = 'NEW' AND w.status = 'LEARNING' AND w.scheduler = 'HONMANI' AND w.ignored = 0 AND (c.buried_until IS NULL OR c.buried_until <= :now)",
    )
    fun observeNewCardKeys(now: Long): Flow<List<WordKey>>

    /** Words the reader picked: starred, or answered in review. Those only looked up are left out. */
    @Query(
        "SELECT w.expression FROM word w WHERE w.starred = 1 " +
            "OR EXISTS (SELECT 1 FROM review_card c WHERE c.word_id = w.id AND c.state != 'NEW')",
    )
    fun observePicked(): Flow<List<String>>

    /** Every word including the ignored ones, to work out [WordKnowledge]. */
    @Query("SELECT * FROM word")
    fun observeEvery(): Flow<List<WordEntity>>

    /** The ignored words, by written form. */
    @Query("SELECT * FROM word WHERE ignored = 1 ORDER BY expression, reading")
    fun observeIgnored(): Flow<List<WordEntity>>

    @Query("UPDATE word SET ignored = :ignored, updated_at = :now WHERE id = :id")
    suspend fun setIgnored(id: Long, ignored: Boolean, now: Long = UpdateClock.now())

    /**
     * Words suggested for Anki: being learned, not in Anki yet, and looked up more than once
     * (a repeat in the same sentence within the hour doesn't count, see [WordRepository.record]).
     */
    @Query("SELECT * FROM word WHERE $SUGGESTED ORDER BY rank_key DESC, id DESC")
    fun observeSuggested(): Flow<List<WordEntity>>

    @Query("SELECT COUNT(*) FROM word WHERE $SUGGESTED")
    fun countSuggested(): Flow<Int>

    @Query("SELECT COUNT(*) FROM word WHERE status = 'LEARNING' AND ignored = 0")
    fun countLearning(): Flow<Int>

    @Query("SELECT COUNT(*) FROM word WHERE starred = 1 AND ignored = 0")
    fun countStarred(): Flow<Int>

    @Query("SELECT COUNT(*) FROM word WHERE status = 'LEARNED' AND ignored = 0")
    fun countLearned(): Flow<Int>

    @Query("SELECT COUNT(*) FROM word WHERE anki_note_id IS NOT NULL")
    fun countInAnki(): Flow<Int>

    /** All lookups ever counted, for statistics; see [LookupEventEntity]. */
    @Query("SELECT COUNT(*) FROM lookup_event")
    fun countLookups(): Flow<Int>

    /** When the latest lookups happened, newest first (to find where the latest session began). */
    @Query("SELECT looked_up_at FROM lookup_event ORDER BY looked_up_at DESC LIMIT :limit")
    fun observeLookupTimes(limit: Int): Flow<List<Long>>

    /** Words looked up at [from] or later, the latest first. */
    @Query("SELECT * FROM word WHERE last_looked_up_at >= :from AND lookup_count > 0 AND ignored = 0 ORDER BY last_looked_up_at DESC, id DESC")
    fun observeLookedUpSince(from: Long): Flow<List<WordEntity>>

    /** Lookups since [from] (epoch milliseconds). */
    @Query("SELECT COUNT(*) FROM lookup_event WHERE looked_up_at >= :from")
    fun countLookupsSince(from: Long): Flow<Int>

    @Query("SELECT looked_up_at FROM lookup_event WHERE looked_up_at >= :from")
    fun observeLookupTimesSince(from: Long): Flow<List<Long>>

    @Query("SELECT COUNT(*) FROM lookup_event WHERE book_id = :bookId")
    fun countLookups(bookId: Long): Flow<Int>

    /** Saved words (not ignored) with a kept lookup in a library book. */
    @Query(
        "SELECT COUNT(DISTINCT word_lookup.word_id) FROM word_lookup JOIN word ON word.id = word_lookup.word_id " +
            "WHERE word_lookup.book_id = :bookId AND word.ignored = 0",
    )
    fun countBookWords(bookId: Long): Flow<Int>

    /** Words with a kept lookup in [bookId], for the Words tab's book filter. */
    @Query("SELECT DISTINCT word_id FROM word_lookup WHERE book_id = :bookId")
    fun observeBookWordIds(bookId: Long): Flow<List<Long>>

    /** Books with at least one kept lookup. */
    @Query("SELECT DISTINCT book_id FROM word_lookup WHERE book_id IS NOT NULL")
    fun observeLookedUpBookIds(): Flow<List<Long>>

    @Insert
    suspend fun insertLookupEvent(event: LookupEventEntity): Long

    @Query("DELETE FROM lookup_event WHERE id = :id")
    suspend fun deleteLookupEvent(id: Long)

    @Query("SELECT * FROM lookup_event WHERE id = :id")
    suspend fun lookupEvent(id: Long): LookupEventEntity?

    /** Takes back a counted lookup and leaves a marker for its moment, in one transaction. */
    @Transaction
    suspend fun uncountLookupEvent(id: Long) {
        val event = lookupEvent(id) ?: return
        putTombstone(SyncKeys.LOOKUP_EVENT, SyncKeys.lookupEvent(event.lookedUpAt))
        deleteLookupEvent(id)
    }

    @Query("DELETE FROM word_lookup WHERE id = :id")
    suspend fun deleteLookupRow(id: Long)

    @Query("SELECT * FROM word_lookup WHERE id = :id")
    suspend fun lookup(id: Long): WordLookupEntity?

    /** Deletes the lookup and leaves a marker, in one transaction. */
    @Transaction
    suspend fun deleteLookup(id: Long) {
        val lookup = lookup(id) ?: return
        val word = find(lookup.wordId)
        if (word != null) {
            putTombstone(SyncKeys.WORD_LOOKUP, SyncKeys.wordLookup(word.expression, word.reading, lookup.lookedUpAt, lookup.surface))
        }
        deleteLookupRow(id)
    }

    @Query("SELECT * FROM word WHERE id = :id")
    suspend fun find(id: Long): WordEntity?

    @Query("SELECT * FROM word WHERE expression = :expression AND reading = :reading")
    suspend fun find(expression: String, reading: String): WordEntity?

    @Insert
    suspend fun insertRow(word: WordEntity): Long

    /**
     * Adds the word; a marker of a deleted word with the same spelling goes. Stamped now only if the
     * reader chose something ([byReader], such as an import): a word merely looked up must not beat their star or note on another phone.
     */
    @Transaction
    suspend fun insert(word: WordEntity, byReader: Boolean = false): Long {
        clearTombstone(SyncKeys.WORD, SyncKeys.word(word.expression, word.reading))
        val chosen = byReader || word.status != WordStatus.LEARNING || word.starred || word.ignored || word.note.isNotEmpty() || word.furigana.isNotEmpty()
        return insertRow(word.copy(updatedAt = if (chosen) UpdateClock.now() else 0))
    }

    @Update
    suspend fun updateRow(word: WordEntity)

    /**
     * Saves the word. Its [WordEntity.updatedAt] moves to now only when a field the reader sets
     * (status, starred, ignored, note, furigana, gloss) changed; counters and dates from a lookup don't.
     */
    @Transaction
    suspend fun update(word: WordEntity) {
        val old = find(word.id) ?: return
        val edited = old.status != word.status || old.starred != word.starred || old.ignored != word.ignored ||
            old.note != word.note || old.furigana != word.furigana || old.gloss != word.gloss
        updateRow(word.copy(updatedAt = if (edited) UpdateClock.now() else old.updatedAt))
    }

    @Query("UPDATE word SET gloss = :gloss, updated_at = :now WHERE id = :id")
    suspend fun setGloss(id: Long, gloss: String, now: Long = UpdateClock.now())

    @Query("UPDATE word_lookup SET sentence = :sentence, surface_start = :start, surface_end = :end WHERE id = :id")
    suspend fun setLookupSentence(id: Long, sentence: String, start: Int, end: Int)

    @Query("UPDATE word SET last_sentence = :sentence, last_surface_start = :start, last_surface_end = :end, updated_at = :now WHERE id = :id")
    suspend fun setLastSentence(id: Long, sentence: String, start: Int, end: Int, now: Long = UpdateClock.now())

    @Query("UPDATE word SET note = :note, updated_at = :now WHERE id = :id")
    suspend fun setNote(id: Long, note: String, now: Long = UpdateClock.now())

    /** Words whose furigana the reader corrected: the suggestions for Read aloud pronunciations. */
    @Query("SELECT * FROM word WHERE furigana != '' AND ignored = 0 ORDER BY last_looked_up_at DESC")
    suspend fun withCorrectedFurigana(): List<WordEntity>

    @Query("UPDATE word SET furigana = :furigana, updated_at = :now WHERE id = :id")
    suspend fun setFurigana(id: Long, furigana: String, now: Long = UpdateClock.now())

    /** A starred word is wanted, so it is ignored no longer (a name, say). */
    @Query("UPDATE word SET starred = :starred, ignored = CASE WHEN :starred THEN 0 ELSE ignored END, updated_at = :now WHERE id = :id")
    suspend fun setStarred(id: Long, starred: Boolean, now: Long = UpdateClock.now())

    @Query("UPDATE word SET anki_note_id = :noteId, scheduler = CASE WHEN :noteId IS NULL THEN 'HONMANI' ELSE 'ANKI' END WHERE id = :id")
    suspend fun setAnkiNote(id: Long, noteId: Long?)

    @Query("UPDATE word SET scheduler = 'HONMANI' WHERE id = :id")
    suspend fun reviewHereToo(id: Long)

    /** Those of [ids] that are Anki's to review but have no card known here (they came from a backup) become Honmani's; how many. */
    @Query("UPDATE word SET scheduler = 'HONMANI' WHERE id IN (:ids) AND scheduler = 'ANKI' AND anki_note_id IS NULL")
    suspend fun reviewHere(ids: List<Long>): Int

    /** Words among [expressions] that are in Anki, to mark them in the lookup panel. */
    @Query("SELECT * FROM word WHERE anki_note_id IS NOT NULL AND expression IN (:expressions)")
    suspend fun inAnki(expressions: List<String>): List<WordEntity>

    /**
     * Moves the word to Known. [learnedAt] dates it for the summary (null for bulk marks); a word
     * already Known keeps its date.
     */
    @Query("UPDATE word SET learned_at = CASE WHEN status = 'LEARNED' THEN learned_at ELSE :learnedAt END, status = 'LEARNED', updated_at = :now WHERE id = :id")
    suspend fun markLearned(id: Long, now: Long = UpdateClock.now(), learnedAt: Long? = now)

    @Query("UPDATE word SET status = 'LEARNING', learned_at = NULL, updated_at = :now WHERE id = :id")
    suspend fun markLearning(id: Long, now: Long = UpdateClock.now())

    @Query("DELETE FROM word WHERE id = :id")
    suspend fun deleteRow(id: Long)

    @Query("SELECT COUNT(*) FROM review_card WHERE word_id = :id")
    suspend fun cardCount(id: Long): Int

    /** Deletes the word with its lookups and card, and leaves markers for the word and its card, in one transaction. */
    @Transaction
    suspend fun delete(id: Long) {
        val word = find(id) ?: return
        val now = UpdateClock.now()
        putTombstone(SyncKeys.WORD, SyncKeys.word(word.expression, word.reading), now)
        if (cardCount(id) > 0) putTombstone(SyncKeys.REVIEW_CARD, SyncKeys.reviewCard(word.expression, word.reading), now)
        deleteRow(id)
    }

    @Insert
    suspend fun insertLookup(lookup: WordLookupEntity): Long

    @Insert
    suspend fun insertLookups(lookups: List<WordLookupEntity>)

    @Query("SELECT * FROM word_lookup WHERE word_id = :wordId ORDER BY id")
    suspend fun allLookups(wordId: Long): List<WordLookupEntity>

    /** The days the word was read without a lookup ([ReadDayEntity]), to put back with it after a delete. */
    @Query("SELECT * FROM read_day WHERE word_id = :wordId ORDER BY day")
    suspend fun readDays(wordId: Long): List<ReadDayEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReadDays(days: List<ReadDayEntity>)

    /** The latest lookups of a word, newest first. */
    @Query(
        "SELECT * FROM word_lookup WHERE word_id = :wordId " +
            "ORDER BY looked_up_at DESC, id DESC LIMIT :limit",
    )
    fun observeLookups(wordId: Long, limit: Int): Flow<List<WordLookupEntity>>

    @Query(
        "SELECT * FROM word_lookup WHERE word_id = :wordId " +
            "ORDER BY looked_up_at DESC, id DESC LIMIT 1",
    )
    suspend fun latestLookup(wordId: Long): WordLookupEntity?

    /** The word containing [kanji] that was looked up first of all; null if none ever was. */
    @Query(
        "SELECT * FROM word WHERE instr(expression, :kanji) > 0 AND ignored = 0 AND lookup_count > 0 AND first_looked_up_at > 0 " +
            "ORDER BY first_looked_up_at, id LIMIT 1",
    )
    suspend fun firstLookedUpWith(kanji: String): WordEntity?

    /**
     * The kept lookups of sentences in which several words were looked up; those of ignored words and of a single kana (a tap that missed) left out, as
     * are those of books that are hidden, or gone, so that nobody can say whether they were.
     */
    @Query(
        "SELECT word_lookup.* FROM word_lookup JOIN word ON word.id = word_lookup.word_id " +
            "WHERE word.ignored = 0 AND (word_lookup.book_id IS NULL OR word_lookup.book_id IN (SELECT id FROM book WHERE hidden = 0)) " +
            "AND (length(word.expression) > 1 OR word.expression >= '一') AND word_lookup.sentence IN (" +
            "SELECT sentence FROM word_lookup WHERE origin = 'READER' AND sentence <> '' GROUP BY sentence HAVING COUNT(DISTINCT word_id) > 1)",
    )
    suspend fun lookupsSharingASentence(): List<WordLookupEntity>

    /** The words looked up in a book at [from] or later, the latest first. */
    @Query(
        "SELECT word.* FROM word JOIN word_lookup ON word_lookup.word_id = word.id " +
            "WHERE word_lookup.book_id = :bookId AND word_lookup.looked_up_at >= :from AND word.ignored = 0 " +
            "GROUP BY word.id ORDER BY MAX(word_lookup.looked_up_at) DESC, word.id DESC LIMIT :limit",
    )
    suspend fun lastWordsOf(bookId: Long, from: Long, limit: Int): List<WordEntity>

    /** The sentence of a book's latest lookup at [from] or later that has one. */
    @Query(
        "SELECT sentence FROM word_lookup WHERE book_id = :bookId AND looked_up_at >= :from AND sentence <> '' " +
            "ORDER BY looked_up_at DESC, id DESC LIMIT 1",
    )
    suspend fun lastSentenceOf(bookId: Long, from: Long): String?

    /** Keeps the [keep] latest lookups of a word. */
    @Query(
        "DELETE FROM word_lookup WHERE word_id = :wordId AND id NOT IN " +
            "(SELECT id FROM word_lookup WHERE word_id = :wordId " +
            "ORDER BY looked_up_at DESC, id DESC LIMIT :keep)",
    )
    suspend fun pruneLookups(wordId: Long, keep: Int)
}

private const val SUGGESTED = "ignored = 0 AND status = 'LEARNING' AND anki_note_id IS NULL AND lookup_count >= 2"
