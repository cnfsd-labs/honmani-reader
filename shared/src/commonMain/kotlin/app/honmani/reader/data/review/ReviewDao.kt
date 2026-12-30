package app.honmani.reader.data.review

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import androidx.room.Upsert
import app.honmani.reader.data.merge.SyncKeys
import app.honmani.reader.data.merge.TombstoneWriter
import app.honmani.reader.data.merge.UpdateClock
import app.honmani.reader.data.words.WordEntity
import kotlinx.coroutines.flow.Flow

/** A card with its word. */
data class CardWithWord(
    @Embedded val card: ReviewCardEntity,
    @Relation(parentColumn = "word_id", entityColumn = "id") val word: WordEntity,
)

/** A word with a card in review: its id and how it is written. */
data class ReviewWord(val id: Long, val expression: String)

/** A word reviewed today; [carried]: its first review was before today (a new card is not [carried]). */
data class ReviewedToday(val wordId: Long, val carried: Boolean)

/** How a word is written and read. */
data class DeckWordKey(val expression: String, val reading: String)

@Dao
interface ReviewDao : TombstoneWriter {
    /** Words in review under Honmani's own scheduler, the only ones reading can move. */
    @Query(
        "SELECT w.id AS id, w.expression AS expression FROM review_card c JOIN word w ON w.id = c.word_id " +
            "WHERE c.state = 'REVIEW' AND w.scheduler = 'HONMANI' AND w.ignored = 0",
    )
    suspend fun reviewWords(): List<ReviewWord>

    @Query("SELECT * FROM review_card WHERE word_id = :wordId")
    suspend fun find(wordId: Long): ReviewCardEntity?

    @Query("SELECT * FROM review_card")
    fun observeAll(): Flow<List<ReviewCardEntity>>

    @Query("SELECT COUNT(*) FROM review_card")
    fun observeCardCount(): Flow<Int>

    /** The cards Honmani asks, for what it says about them all: not those left to Anki or of ignored words. */
    @Query("SELECT c.* FROM review_card c JOIN word w ON w.id = c.word_id WHERE w.scheduler = 'HONMANI' AND w.ignored = 0")
    fun observeAsked(): Flow<List<ReviewCardEntity>>

    @Query("SELECT COUNT(*) FROM review_card c JOIN word w ON w.id = c.word_id WHERE c.state = 'REVIEW' AND w.scheduler = 'HONMANI' AND w.ignored = 0")
    fun observeCardsInReviewCount(): Flow<Int>

    /** Creates the card if the word has none; -1 if it already has one. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCardRow(card: ReviewCardEntity): Long

    @Query("SELECT * FROM word WHERE id = :id")
    suspend fun wordById(id: Long): WordEntity?

    /**
     * A new card removes the marker of a deleted one. Never answered, it knows nothing yet: unstamped,
     * so it can't replace the review memory of the same word on another phone.
     */
    @Transaction
    suspend fun insertIfMissing(card: ReviewCardEntity): Long {
        val id = insertCardRow(card.copy(updatedAt = if (card.reps == 0) 0 else UpdateClock.now()))
        if (id != -1L) clearCardTombstone(card.wordId)
        return id
    }

    @Upsert
    suspend fun upsertRow(card: ReviewCardEntity)

    /** Stamped now. */
    @Transaction
    suspend fun upsert(card: ReviewCardEntity) {
        upsertRow(card.copy(updatedAt = UpdateClock.now()))
        clearCardTombstone(card.wordId)
    }

    /**
     * Puts back the card an answer started from. A card that was never answered (reps 0) knows nothing:
     * unstamped like [insertIfMissing], so the blank card can't replace the same word's real review
     * memory from another phone. Any other card is stamped now, like [upsert].
     */
    @Transaction
    suspend fun restoreBefore(card: ReviewCardEntity) {
        upsertRow(card.copy(updatedAt = if (card.reps == 0) 0 else UpdateClock.now()))
        clearCardTombstone(card.wordId)
    }

    @Query("DELETE FROM review_card WHERE word_id = :wordId")
    suspend fun deleteCardRow(wordId: Long)

    /** Deletes the card and leaves a marker, in one transaction. */
    @Transaction
    suspend fun delete(wordId: Long) {
        val word = wordById(wordId)
        if (word != null && find(wordId) != null) {
            putTombstone(SyncKeys.REVIEW_CARD, SyncKeys.reviewCard(word.expression, word.reading))
        }
        deleteCardRow(wordId)
    }

    /** Cards in review of Honmani's own scheduler that are due before [cutoff], not buried at [now] and not retired. */
    @Query("SELECT COUNT(*) FROM review_card c JOIN word w ON w.id = c.word_id WHERE $DUE")
    suspend fun dueCount(cutoff: Long, now: Long, retireAfter: Double): Int

    /** When the cards of [dueCount]'s kind that come up before [until] are due, a buried one when it is back. */
    @Query(
        "SELECT MAX(c.due, COALESCE(c.buried_until, 0)) FROM review_card c JOIN word w ON w.id = c.word_id WHERE c.state = 'REVIEW' " +
            "AND w.scheduler = 'HONMANI' AND w.ignored = 0 AND MAX(c.due, COALESCE(c.buried_until, 0)) < :until " +
            "AND c.stability < :retireAfter",
    )
    fun observeDueTimes(until: Long, retireAfter: Double): Flow<List<Long>>

    /** [dueCount] limited to words reviewed since [from] (the start of today): the daily limit always lets these through. */
    @Query(
        "SELECT COUNT(*) FROM review_card c JOIN word w ON w.id = c.word_id WHERE $DUE " +
            "AND c.word_id IN (SELECT word_id FROM review_log WHERE at >= :from)",
    )
    suspend fun dueCountReviewedSince(cutoff: Long, now: Long, from: Long, retireAfter: Double): Int

    /** Words reviewed since [from] that had a review before: the `carried` rows of [reviewedSince], counted. */
    @Query("SELECT COUNT(DISTINCT l.word_id) FROM review_log l WHERE l.at >= :from AND $REVIEWED_BEFORE")
    suspend fun carriedReviewCountSince(from: Long): Int

    /** The due cards' words, most overdue first (the daily limit cuts this list). */
    @Query("SELECT w.id AS id, w.expression AS expression FROM review_card c JOIN word w ON w.id = c.word_id WHERE $DUE ORDER BY c.due, c.word_id")
    fun observeDueWords(cutoff: Long, now: Long, retireAfter: Double): Flow<List<ReviewWord>>

    @Query("SELECT w.id AS id, w.expression AS expression FROM review_card c JOIN word w ON w.id = c.word_id WHERE $DUE ORDER BY c.due, c.word_id")
    suspend fun dueWords(cutoff: Long, now: Long, retireAfter: Double): List<ReviewWord>

    /** Of the due cards, those forgotten since [from] (the start of today): they are asked once more. */
    @Query("SELECT COUNT(*) FROM review_card c JOIN word w ON w.id = c.word_id WHERE $DUE AND c.last_grade = 1 AND c.last_review_at >= :from")
    fun observeForgottenSince(cutoff: Long, now: Long, from: Long, retireAfter: Double): Flow<Int>

    /** Words with a review since [from] (the start of today), and whether they had one before. */
    @Query(
        "SELECT l.word_id AS wordId, (SELECT MIN($BEFORE) FROM review_log r WHERE r.word_id = l.word_id) < :from AS carried " +
            "FROM review_log l WHERE l.at >= :from GROUP BY l.word_id",
    )
    fun observeReviewedSince(from: Long): Flow<List<ReviewedToday>>

    @Query(
        "SELECT l.word_id AS wordId, (SELECT MIN($BEFORE) FROM review_log r WHERE r.word_id = l.word_id) < :from AS carried " +
            "FROM review_log l WHERE l.at >= :from GROUP BY l.word_id",
    )
    suspend fun reviewedSince(from: Long): List<ReviewedToday>

    /** Most overdue first. */
    @Transaction
    @Query("SELECT c.* FROM review_card c JOIN word w ON w.id = c.word_id WHERE $DUE ORDER BY c.due, c.word_id LIMIT :limit")
    suspend fun dueCards(cutoff: Long, now: Long, limit: Int, retireAfter: Double): List<CardWithWord>

    /** Introduced cards not reviewed yet, in the order they were introduced. */
    @Transaction
    @Query(
        "SELECT c.* FROM review_card c JOIN word w ON w.id = c.word_id WHERE c.state = 'NEW' AND w.scheduler = 'HONMANI' AND w.ignored = 0 AND $TO_START " +
            "AND (c.buried_until IS NULL OR c.buried_until <= :now) ORDER BY c.added_at, c.word_id LIMIT :limit",
    )
    suspend fun newCards(now: Long, limit: Int): List<CardWithWord>

    @Transaction
    @Query("SELECT * FROM review_card WHERE word_id = :wordId")
    suspend fun cardWithWord(wordId: Long): CardWithWord?

    /** Learning words of Honmani's scheduler that have no card yet (or of those the starred ones), best ranked first. */
    @Query("SELECT w.id FROM word w WHERE $UNINTRODUCED ORDER BY w.rank_key DESC, w.id DESC LIMIT :limit")
    suspend fun unintroducedIds(limit: Int, starredOnly: Boolean): List<Long>

    /** The words of [unintroducedIds], all of them. */
    @Query("SELECT w.* FROM word w WHERE $UNINTRODUCED ORDER BY w.rank_key DESC, w.id DESC")
    suspend fun unintroducedWords(starredOnly: Boolean): List<WordEntity>

    /** Cards of Learning words in review that are not due yet, soonest due first (to review early). */
    @Transaction
    @Query(
        "SELECT c.* FROM review_card c JOIN word w ON w.id = c.word_id WHERE c.state = 'REVIEW' AND w.scheduler = 'HONMANI' " +
            "AND w.ignored = 0 AND w.status = 'LEARNING' AND c.due >= :cutoff AND (c.buried_until IS NULL OR c.buried_until <= :now) " +
            "ORDER BY c.due, c.word_id",
    )
    suspend fun notDueLearningCards(cutoff: Long, now: Long): List<CardWithWord>

    @Query("SELECT COUNT(*) FROM word w WHERE $UNINTRODUCED")
    fun observeUnintroducedCount(starredOnly: Boolean): Flow<Int>

    /** Introduced, not yet reviewed and not buried at [now]. */
    @Query(
        "SELECT COUNT(*) FROM review_card c JOIN word w ON w.id = c.word_id WHERE c.state = 'NEW' AND w.scheduler = 'HONMANI' AND w.ignored = 0 AND $TO_START " +
            "AND (c.buried_until IS NULL OR c.buried_until <= :now)",
    )
    fun observeNewCardCount(now: Long): Flow<Int>

    /** The words of [firstReviewsSince]. */
    @Query("SELECT DISTINCT w.expression, w.reading FROM review_log l JOIN word w ON w.id = l.word_id WHERE l.at >= :from AND NOT $REVIEWED_BEFORE")
    fun observeFirstReviewedSince(from: Long): Flow<List<DeckWordKey>>

    @Query("SELECT COUNT(DISTINCT l.word_id) FROM review_log l WHERE l.at >= :from AND NOT $REVIEWED_BEFORE")
    fun observeFirstReviewsSince(from: Long): Flow<Int>

    @Insert
    suspend fun insertLogRow(log: ReviewLogEntity): Long

    @Transaction
    suspend fun insertLog(log: ReviewLogEntity): Long {
        wordById(log.wordId)?.let { clearTombstone(SyncKeys.REVIEW_LOG, SyncKeys.reviewLog(it.expression, it.reading, log.at, log.grade)) }
        return insertLogRow(log)
    }

    /** The word's reviews, latest first. */
    @Query("SELECT * FROM review_log WHERE word_id = :wordId ORDER BY at DESC, id DESC")
    suspend fun logsOf(wordId: Long): List<ReviewLogEntity>

    /** How often the word was really reviewed. */
    @Query("SELECT COUNT(*) FROM review_log WHERE word_id = :wordId")
    suspend fun logCount(wordId: Long): Int

    @Query("SELECT * FROM review_log WHERE id = :id")
    suspend fun logById(id: Long): ReviewLogEntity?

    @Query("DELETE FROM review_log WHERE id = :id")
    suspend fun deleteLogRow(id: Long)

    /** The review Undo: deletes the log entry and leaves a marker, in one transaction. */
    @Transaction
    suspend fun deleteLog(id: Long) {
        val log = logById(id) ?: return
        wordById(log.wordId)?.let { putTombstone(SyncKeys.REVIEW_LOG, SyncKeys.reviewLog(it.expression, it.reading, log.at, log.grade)) }
        deleteLogRow(id)
    }

    @Query("SELECT * FROM review_log WHERE at >= :from ORDER BY at, id")
    fun observeLogsSince(from: Long): Flow<List<ReviewLogEntity>>

    /** The reviews after [after] up to [until], in order. */
    @Query("SELECT * FROM review_log WHERE at > :after AND at <= :until ORDER BY at, id")
    suspend fun logsBetween(after: Long, until: Long): List<ReviewLogEntity>

    @Query("SELECT COUNT(*) FROM review_log WHERE at >= :from")
    suspend fun reviewsSince(from: Long): Int

    /** Words forgotten at least once since [from], in order. */
    @Query("SELECT w.* FROM word w JOIN (SELECT word_id, MIN(id) AS first_id FROM review_log WHERE at >= :from AND grade = 1 GROUP BY word_id) l ON l.word_id = w.id WHERE w.ignored = 0 ORDER BY l.first_id")
    suspend fun forgottenSince(from: Long): List<WordEntity>

    /** Words whose first review was at [from] or later (new cards done today). */
    @Query("SELECT COUNT(DISTINCT l.word_id) FROM review_log l WHERE l.at >= :from AND NOT $REVIEWED_BEFORE")
    suspend fun firstReviewsSince(from: Long): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertReadDay(day: ReadDayEntity): Long

    @Query("UPDATE read_day SET count = count + 1 WHERE word_id = :wordId AND day = :day")
    suspend fun incrementReadDay(wordId: Long, day: Long)

    @Query("SELECT COALESCE(SUM(count), 0) FROM read_day WHERE word_id = :wordId AND day = :day")
    suspend fun readsOn(wordId: Long, day: Long): Int
}

private suspend fun ReviewDao.clearCardTombstone(wordId: Long) {
    val word = wordById(wordId) ?: return
    clearTombstone(SyncKeys.REVIEW_CARD, SyncKeys.reviewCard(word.expression, word.reading))
}

/** Due: in review, Honmani's own, due before the cutoff, not buried, and not retired (stability under `:retireAfter`). */
private const val DUE =
    "c.state = 'REVIEW' AND w.scheduler = 'HONMANI' AND w.ignored = 0 AND c.due < :cutoff AND (c.buried_until IS NULL OR c.buried_until <= :now) " +
        "AND c.stability < :retireAfter"

/** When the review before log row `r` was, or its own time without one: a card carried over from Anki was learned before its first row here. */
private const val BEFORE = "(r.at - r.elapsed_days * 86400000)"

/** The word of log row `l` had a review before `:from`. Looks only at words reviewed since, not at the whole log. */
private const val REVIEWED_BEFORE = "EXISTS (SELECT 1 FROM review_log r WHERE r.word_id = l.word_id AND $BEFORE < :from)"

/** A card to start: of a word being learned, or of a known one the reader started over. */
private const val TO_START = "(w.status = 'LEARNING' OR EXISTS (SELECT 1 FROM review_log r WHERE r.word_id = w.id))"

/** Words of grammar, tapped by mistake more often than to learn them: no card of their own, unless they are starred. */
private const val PARTICLES =
    "'の','は','が','を','に','へ','と','で','も','や','か','ね','よ','わ','さ','ぞ','ぜ','な','ば','て','た','だ','です','ます','から','まで','より','って','けど','ので','のに'"

private const val UNINTRODUCED =
    "w.ignored = 0 AND w.status = 'LEARNING' AND w.scheduler = 'HONMANI' AND (w.starred = 1 OR NOT :starredOnly) " +
        "AND (w.starred = 1 OR w.expression NOT IN ($PARTICLES)) AND NOT EXISTS (SELECT 1 FROM review_card c WHERE c.word_id = w.id)"
