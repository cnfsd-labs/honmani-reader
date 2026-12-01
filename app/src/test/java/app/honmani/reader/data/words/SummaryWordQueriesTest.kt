package app.honmani.reader.data.words

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.honmani.reader.data.HonmaniDatabase
import app.honmani.reader.data.stats.TopLookup
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The reading summary's word figures: new words and the most looked-up word in a period. */
@RunWith(RobolectricTestRunner::class)
class SummaryWordQueriesTest {
    private lateinit var database: HonmaniDatabase
    private lateinit var dao: WordDao

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), HonmaniDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = database.wordDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    private suspend fun word(
        expression: String,
        firstAt: Long,
        ignored: Boolean = false,
        lookups: List<Long> = emptyList(),
        lookupCount: Int = lookups.size,
        origin: LookupOrigin = LookupOrigin.READER,
    ): Long {
        val id = dao.insert(
            WordEntity(
                expression = expression, reading = "よみ", gloss = "", lookupCount = lookupCount, ignored = ignored,
                firstLookedUpAt = firstAt, lastLookedUpAt = firstAt, rankKey = 0.0, lastSentence = "", lastSurfaceStart = 0, lastSurfaceEnd = 0,
            ),
        )
        dao.insertLookups(lookups.map { WordLookupEntity(wordId = id, surface = expression, sentence = "", surfaceStart = 0, surfaceEnd = 0, lookedUpAt = it, origin = origin) })
        return id
    }

    @Test
    fun newWordsCountFirstLookupsInThePeriodOnly() = runTest {
        word("前", firstAt = 99, lookupCount = 1)
        word("中", firstAt = 100, lookupCount = 1)
        word("後", firstAt = 199, lookupCount = 1)
        word("外", firstAt = 200, lookupCount = 1)
        word("無視", firstAt = 150, ignored = true, lookupCount = 1)
        word("準備", firstAt = 150, lookupCount = 0)

        assertEquals(2, dao.observeNewWordCount(100, 200).first())
    }

    @Test
    fun theTopLookupIsTheMostLookedUpInThePeriod_theLatestOnATie() = runTest {
        word("猫", firstAt = 0, lookups = listOf(10, 110, 120))
        word("犬", firstAt = 0, lookups = listOf(130, 140, 150))
        word("鳥", firstAt = 0, lookups = listOf(101))
        word("無視", firstAt = 0, ignored = true, lookups = listOf(101, 102, 103, 104))

        assertEquals(TopLookup("犬", "よみ", 2), dao.observeTopLookup(100, 145).first())
        assertEquals(TopLookup("犬", "よみ", 3), dao.observeTopLookup(100, 200).first())
        assertNull(dao.observeTopLookup(500, 600).first())
    }

    @Test
    fun preparedSentencesAreNoLookups() = runTest {
        word("猫", firstAt = 0, lookups = listOf(110))
        word("準備", firstAt = 0, lookupCount = 0, lookups = listOf(120, 130), origin = LookupOrigin.PREPARE)

        assertEquals(TopLookup("猫", "よみ", 1), dao.observeTopLookup(100, 200).first())
    }

    @Test
    fun onATieOfKeptLookupsTheWordWithMoreLookupsInAllWins() = runTest {
        word("猫", firstAt = 0, lookups = listOf(110, 120), lookupCount = 30)
        word("犬", firstAt = 0, lookups = listOf(130, 140), lookupCount = 12)

        assertEquals(TopLookup("猫", "よみ", 2), dao.observeTopLookup(100, 200).first())
    }

    @Test
    fun wordsLearnedCountKnownMarksInThePeriod_notBulkOnesOrUnmarkedOnes() = runTest {
        dao.markLearned(word("前", firstAt = 0), now = 99)
        dao.markLearned(word("中", firstAt = 0), now = 150)
        dao.markLearned(word("一括", firstAt = 0), now = 150, learnedAt = null)
        val back = word("戻", firstAt = 0)
        dao.markLearned(back, now = 160)
        dao.markLearning(back, now = 170)
        dao.markLearned(word("無視", firstAt = 0, ignored = true), now = 150)
        val again = word("再", firstAt = 0)
        dao.markLearned(again, now = 120)
        // Marking a Known word again keeps its date.
        dao.markLearned(again, now = 500)

        assertEquals(2, dao.observeLearnedCount(100, 200).first())
        assertNull(dao.find(back)!!.learnedAt)
        assertEquals(120L, dao.find(again)!!.learnedAt)
    }
}
