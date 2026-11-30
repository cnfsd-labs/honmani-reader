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

    private suspend fun word(expression: String, firstAt: Long, ignored: Boolean = false, lookups: List<Long> = emptyList()): Long {
        val id = dao.insert(
            WordEntity(
                expression = expression, reading = "よみ", gloss = "", lookupCount = lookups.size, ignored = ignored,
                firstLookedUpAt = firstAt, lastLookedUpAt = firstAt, rankKey = 0.0, lastSentence = "", lastSurfaceStart = 0, lastSurfaceEnd = 0,
            ),
        )
        dao.insertLookups(lookups.map { WordLookupEntity(wordId = id, surface = expression, sentence = "", surfaceStart = 0, surfaceEnd = 0, lookedUpAt = it) })
        return id
    }

    @Test
    fun newWordsCountFirstLookupsInThePeriodOnly() = runTest {
        word("前", firstAt = 99)
        word("中", firstAt = 100)
        word("後", firstAt = 199)
        word("外", firstAt = 200)
        word("無視", firstAt = 150, ignored = true)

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
}
