package app.honmani.reader.data.difficulty

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BookWordCountsTest {
    private val words = BookWords(
        keys = listOf("食べる", "猫"),
        ranks = intArrayOf(100, 200),
        positions = listOf(shortArrayOf(1, 5, 9), shortArrayOf(3)),
    )

    @Test
    fun countsTheDictionaryFormsUses_andZeroForAWordNotInTheBook() = runBlocking {
        val counts = BookWordCounts({ words }, Dispatchers.Unconfined)

        assertEquals(3, counts.count("book", "食べる"))
        assertEquals(1, counts.count("book", "猫"))
        assertEquals(0, counts.count("book", "犬"))
    }

    @Test
    fun aBookWithoutKeptWordsHasNoCount_andIsLookedForAgainOnceGraded() = runBlocking {
        var graded = false
        var loads = 0
        val counts = BookWordCounts({ loads++; if (graded) words else null }, Dispatchers.Unconfined)

        assertNull(counts.count("book", "猫"))
        graded = true
        assertEquals(1, counts.count("book", "猫"))
        assertEquals(2, loads)
    }

    @Test
    fun readsTheOpenBooksWordsOnce_andAnotherBooksWhenItOpens() = runBlocking {
        val loaded = mutableListOf<String>()
        val other = BookWords(listOf("猫"), intArrayOf(1), listOf(shortArrayOf(1, 2)))
        val counts = BookWordCounts({ hash -> loaded += hash; if (hash == "a") words else other }, Dispatchers.Unconfined)

        counts.count("a", "猫")
        counts.count("a", "食べる")
        assertEquals(2, counts.count("b", "猫"))
        assertEquals(listOf("a", "b"), loaded)
    }
}
