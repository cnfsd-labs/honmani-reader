package app.honmani.reader.data.library

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.honmani.reader.data.HonmaniDatabase
import app.honmani.reader.data.merge.SyncKeys
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PronunciationDaoTest {
    private lateinit var database: HonmaniDatabase
    private lateinit var dao: PronunciationDao

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), HonmaniDatabase::class.java)
            .allowMainThreadQueries().build()
        dao = database.pronunciationDao()
    }

    @After
    fun tearDown() = database.close()

    private fun item(hash: String, text: String, reading: String, at: Long = 1) = PronunciationEntity(contentHash = hash, text = text, reading = reading, createdAt = at)

    @Test
    fun aNewReadingForTheSameTextReplacesTheOld_andOnlyThatBookSeesIt() = runTest {
        dao.put(item("a", "雨宮", "あめみや"))
        dao.put(item("a", "雨宮", "うみや", at = 2))
        dao.put(item("b", "雨宮", "x"))
        assertEquals(listOf("うみや"), dao.observe("a").first().map { it.reading })
    }

    @Test
    fun deletingABookRemovesItsList() = runTest {
        dao.put(item("a", "北", "きた"))
        dao.put(item("b", "北", "きた"))
        dao.deleteForBook("a")
        assertEquals(emptyList<PronunciationEntity>(), dao.observe("a").first())
        assertEquals(1, dao.observe("b").first().size)
    }

    @Test
    fun replacingWithChangedTextRemovesOldRuleAndRecordsTombstone() = runTest {
        val id = dao.put(item("a", "雨宮", "あめみや", at = 1))
        dao.replace(id, item("a", "天宮", "あめみや", at = 1))

        assertEquals(listOf("天宮" to "あめみや"), dao.observe("a").first().map { it.text to it.reading })
        assertEquals(
            setOf(SyncKeys.PRONUNCIATION to SyncKeys.pronunciation("a", "雨宮")),
            database.tombstoneDao().all().map { it.kind to it.key }.toSet(),
        )
    }

    @Test
    fun replacingWithSameTextUpdatesReadingWithoutTombstone() = runTest {
        val id = dao.put(item("a", "雨宮", "あめみや", at = 1))
        dao.replace(id, item("a", "雨宮", "うみや", at = 1))

        assertEquals(listOf("雨宮" to "うみや"), dao.observe("a").first().map { it.text to it.reading })
        assertEquals(emptyList<Any>(), database.tombstoneDao().all())
    }
}
