package app.honmani.reader.data.dictionary

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DictionaryDao {
    @Query("SELECT * FROM dictionary WHERE status = 'READY' ORDER BY priority, title")
    fun observeReady(): Flow<List<DictionaryEntity>>

    @Query("SELECT * FROM dictionary WHERE status = 'READY' AND enabled = 1")
    suspend fun enabledReady(): List<DictionaryEntity>

    @Query("SELECT * FROM dictionary WHERE status = 'READY'")
    suspend fun allReady(): List<DictionaryEntity>

    @Query("SELECT * FROM dictionary WHERE title = :title LIMIT 1")
    suspend fun findByTitle(title: String): DictionaryEntity?

    @Query("SELECT * FROM dictionary WHERE id = :id")
    suspend fun findById(id: Long): DictionaryEntity?

    /** Returns the new row id. */
    @Insert
    suspend fun insert(dictionary: DictionaryEntity): Long

    @Query(
        "UPDATE dictionary SET status = 'READY', term_count = :termCount, meta_count = :metaCount, " +
            "kanji_count = :kanjiCount WHERE id = :id",
    )
    suspend fun markReady(id: Long, termCount: Int, metaCount: Int = 0, kanjiCount: Int = 0)

    /** Marks a dictionary as importing so lookups/UI stop reading it while its rows are removed. */
    @Query("UPDATE dictionary SET status = 'IMPORTING' WHERE id = :id")
    suspend fun markImporting(id: Long)

    /** Ids of incomplete or deleting dictionaries whose rows need to be swept. */
    @Query("SELECT id FROM dictionary WHERE status = 'IMPORTING'")
    suspend fun incompleteIds(): List<Long>

    @Query("UPDATE dictionary SET enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean)

    /** Gives an update the place of the dictionary it replaces. */
    @Query("UPDATE dictionary SET enabled = :enabled, priority = :priority WHERE id = :id")
    suspend fun setEnabledAndPriority(id: Long, enabled: Boolean, priority: Int)

    /** Its place on the Dictionaries screen and in lookups: lower first. */
    @Query("UPDATE dictionary SET priority = :priority WHERE id = :id")
    suspend fun setPriority(id: Long, priority: Int)

    /** The place after all installed dictionaries, for a new one. */
    @Query("SELECT COALESCE(MAX(priority) + 1, 0) FROM dictionary")
    suspend fun nextPriority(): Int

    /** Deletes the dictionary with its terms and tags. */
    @Query("DELETE FROM dictionary WHERE id = :id")
    suspend fun delete(id: Long)

    /** Removes what an interrupted import left behind. */
    @Query("DELETE FROM dictionary WHERE status = 'IMPORTING'")
    suspend fun deleteIncomplete()
}

/** Keeps [TermDao.findByExpressionOrReading] under SQLite's 999 bound parameters. */
const val MAX_LOOKUP_TEXTS = 400

/** Query used by a test to check that lookups use the expression and reading indexes. */
const val LOOKUP_SQL_PLAN_CHECK =
    "EXPLAIN QUERY PLAN SELECT * FROM term WHERE expression IN ('a', 'b') " +
        "UNION ALL SELECT * FROM term WHERE reading IN ('a', 'b')"

/** Sorts after every text that starts with the same prefix (U+10FFFF; SQLite compares UTF-8 bytes). */
const val PREFIX_END = "\uDBFF\uDFFF"

/** A term without its glossary, for ranking search results before loading the few shown. */
data class TermKey(
    val id: Long,
    @ColumnInfo(name = "dictionary_id") val dictionaryId: Long,
    val expression: String,
    val reading: String,
    val score: Double,
)

/** A term without its glossary, for matching deinflections and word classes before loading winners. */
data class TermRuleKey(
    val id: Long,
    @ColumnInfo(name = "dictionary_id") val dictionaryId: Long,
    val expression: String,
    val reading: String,
    val rules: String,
)

/**
 * Search rows of enabled dictionaries only, so a large disabled one can't use up the row limit.
 * The `+` keeps SQLite on the expression and reading indexes.
 */
private const val ENABLED = "+dictionary_id IN (SELECT id FROM dictionary WHERE enabled = 1 AND status = 'READY')"

/** A written form of a word read [reading]. */
data class TermSpelling(val expression: String, val reading: String)

@Dao
interface TermDao {
    @Insert
    suspend fun insertAll(terms: List<TermEntity>)

    /**
     * Terms whose expression or reading is one of [texts] (at most [MAX_LOOKUP_TEXTS]), from all
     * dictionaries. A term matching both ways appears twice. Written as two branches so that
     * each uses its index; see [LOOKUP_SQL_PLAN_CHECK].
     */
    @Query(
        "SELECT * FROM term WHERE expression IN (:texts) " +
            "UNION ALL SELECT * FROM term WHERE reading IN (:texts)",
    )
    suspend fun findByExpressionOrReading(texts: List<String>): List<TermEntity>

    /**
     * Terms matching [expressionTexts] by expression or [readingTexts] by reading. Written as two
     * branches so each stays on its index; strings containing kanji can be omitted from [readingTexts].
     */
    @Query(
        "SELECT * FROM term WHERE expression IN (:expressionTexts) " +
            "UNION ALL SELECT * FROM term WHERE reading IN (:readingTexts)",
    )
    suspend fun findByExpressionAndReading(
        expressionTexts: List<String>,
        readingTexts: List<String>,
    ): List<TermEntity>

    /** Terms matching [expressionTexts] by written form only (no kanji can match a phonetic reading). */
    @Query("SELECT * FROM term WHERE expression IN (:expressionTexts)")
    suspend fun findByExpression(expressionTexts: List<String>): List<TermEntity>

    /**
     * Light rows of terms matching [expressionTexts] by expression or [readingTexts] by reading,
     * without reading glossary blobs. Each branch stays on its index.
     */
    @Query(
        "SELECT id, dictionary_id, expression, reading, rules FROM term " +
            "WHERE expression IN (:expressionTexts) " +
            "UNION ALL " +
            "SELECT id, dictionary_id, expression, reading, rules FROM term " +
            "WHERE reading IN (:readingTexts)",
    )
    suspend fun ruleKeysByExpressionAndReading(
        expressionTexts: List<String>,
        readingTexts: List<String>,
    ): List<TermRuleKey>

    /** Light rows of terms matching [expressionTexts] by expression only (no kanji can match reading). */
    @Query("SELECT id, dictionary_id, expression, reading, rules FROM term WHERE expression IN (:expressionTexts)")
    suspend fun ruleKeysByExpression(expressionTexts: List<String>): List<TermRuleKey>

    /** The written forms that the entries of the kana [words] also have (しかし: 然し, 併し); of the same entry, so no homophones. */
    @Query(
        "SELECT DISTINCT other.expression AS expression, kana.expression AS reading FROM term AS kana " +
            "JOIN term AS other ON other.reading = kana.expression " +
            "WHERE kana.expression IN (:words) AND kana.reading = kana.expression AND kana.sequence > 0 " +
            "AND other.sequence = kana.sequence AND other.dictionary_id = kana.dictionary_id AND other.expression != kana.expression",
    )
    suspend fun otherSpellings(words: List<String>): List<TermSpelling>

    /** Touches the term table index to warm SQLite's page cache before the first tap. */
    @Query("SELECT id FROM term LIMIT 1")
    suspend fun probeOne(): Long?

    /**
     * Light rows of terms whose written form is at least [from] and below [to]: with `to` the
     * prefix plus [PREFIX_END], the terms starting with a prefix, on the expression index.
     */
    @Query(
        "SELECT id, dictionary_id, expression, reading, score FROM term " +
            "WHERE expression >= :from AND expression < :to AND $ENABLED LIMIT :limit",
    )
    suspend fun keysByExpressionRange(from: String, to: String, limit: Int): List<TermKey>

    /** As [keysByExpressionRange], on the reading. */
    @Query(
        "SELECT id, dictionary_id, expression, reading, score FROM term " +
            "WHERE reading >= :from AND reading < :to AND $ENABLED LIMIT :limit",
    )
    suspend fun keysByReadingRange(from: String, to: String, limit: Int): List<TermKey>

    /** Light rows of terms whose reading is in the range and whose written form matches the GLOB [expression]. */
    @Query(
        "SELECT id, dictionary_id, expression, reading, score FROM term " +
            "WHERE reading >= :from AND reading < :to AND expression GLOB :expression AND $ENABLED LIMIT :limit",
    )
    suspend fun keysByReadingStartAndExpression(from: String, to: String, expression: String, limit: Int): List<TermKey>

    /** Whether any of the dictionary's first terms has word classes (a full scan of a names dictionary takes seconds). */
    @Query(
        "SELECT EXISTS(SELECT 1 FROM (SELECT rules FROM term WHERE dictionary_id = :dictionaryId LIMIT 5000) WHERE rules <> '')",
    )
    suspend fun namesWordClasses(dictionaryId: Long): Boolean

    /** Light rows of terms whose written form matches the GLOB [pattern]. */
    @Query("SELECT id, dictionary_id, expression, reading, score FROM term WHERE expression GLOB :pattern AND $ENABLED LIMIT :limit")
    suspend fun keysByExpressionPattern(pattern: String, limit: Int): List<TermKey>

    /** Light rows of terms whose reading matches the GLOB [pattern]. */
    @Query("SELECT id, dictionary_id, expression, reading, score FROM term WHERE reading GLOB :pattern AND $ENABLED LIMIT :limit")
    suspend fun keysByReadingPattern(pattern: String, limit: Int): List<TermKey>

    /** The terms with [ids] (at most [MAX_LOOKUP_TEXTS]). */
    @Query("SELECT * FROM term WHERE id IN (:ids)")
    suspend fun findByIds(ids: List<Long>): List<TermEntity>

    @Query("SELECT id, dictionary_id, expression, reading, score FROM term WHERE id IN (:ids)")
    suspend fun keysByIds(ids: List<Long>): List<TermKey>

    @Insert
    suspend fun insertPreset(preset: GlossaryPresetEntity)

    /** The preset the dictionary's glossaries are packed with; null if it has none. */
    @Query("SELECT preset FROM glossary_preset WHERE dictionary_id = :dictionaryId")
    suspend fun glossaryPreset(dictionaryId: Long): ByteArray?

    @Query("SELECT COUNT(*) FROM term WHERE dictionary_id = :dictionaryId")
    suspend fun countForDictionary(dictionaryId: Long): Int

    @Query("SELECT * FROM term WHERE dictionary_id = :dictionaryId ORDER BY id")
    suspend fun allForDictionary(dictionaryId: Long): List<TermEntity>
}

@Dao
interface TagDao {
    /** A later definition of the same tag name wins, as in Yomitan. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(tags: List<TagEntity>)

    @Query("SELECT * FROM tag WHERE dictionary_id = :dictionaryId ORDER BY name")
    suspend fun allForDictionary(dictionaryId: Long): List<TagEntity>
}

@Dao
interface KanjiDao {
    @Insert
    suspend fun insertAll(rows: List<KanjiEntity>)

    /** Entries for [characters] (at most [MAX_LOOKUP_TEXTS]), from all dictionaries. */
    @Query("SELECT * FROM kanji WHERE character IN (:characters)")
    suspend fun find(characters: List<String>): List<KanjiEntity>

    /** The kanji a dictionary gives a school grade: the jōyō and name kanji, of the 13,000 in KANJIDIC. */
    @Query("SELECT * FROM kanji WHERE dictionary_id = :dictionaryId AND stats LIKE '%\"grade\"%'")
    suspend fun graded(dictionaryId: Long): List<KanjiEntity>

    @Query("SELECT * FROM kanji WHERE dictionary_id = :dictionaryId ORDER BY id")
    suspend fun allForDictionary(dictionaryId: Long): List<KanjiEntity>
}

@Dao
interface TermMetaDao {
    @Insert
    suspend fun insertAll(rows: List<TermMetaEntity>)

    /** Frequency and pitch rows for [expressions] (at most [MAX_LOOKUP_TEXTS]), all dictionaries. */
    @Query("SELECT * FROM term_meta WHERE expression IN (:expressions)")
    suspend fun find(expressions: List<String>): List<TermMetaEntity>

    /** What kinds of data a dictionary holds, judged by its first rows. */
    @Query("SELECT DISTINCT kind FROM (SELECT kind FROM term_meta WHERE dictionary_id = :dictionaryId LIMIT 2000)")
    suspend fun kinds(dictionaryId: Long): List<TermMetaEntity.Kind>

    /** Touches the term_meta table index to warm SQLite's page cache before the first tap. */
    @Query("SELECT id FROM term_meta LIMIT 1")
    suspend fun probeOne(): Long?
}
