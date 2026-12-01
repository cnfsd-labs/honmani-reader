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

        assertEquals(3, counts.count("book", "食べる")?.count)
        assertEquals(1, counts.count("book", "猫")?.count)
        assertEquals(0, counts.count("book", "犬")?.count)
    }

    @Test
    fun aWordWrittenInKanaCountsUnderItsKanjiHeadword_andTheSearchUsesTheFormMostUsed() = runBlocking {
        val book = BookWords(
            keys = listOf("事", "こと", "コト", "為る", "する"),
            ranks = intArrayOf(1, 1, 1, 2, 2),
            positions = listOf(shortArrayOf(1), shortArrayOf(2, 3, 4), shortArrayOf(5), shortArrayOf(), shortArrayOf(6, 7)),
        )
        val counts = BookWordCounts({ book }, Dispatchers.Unconfined)

        assertEquals(BookUses(5, "こと"), counts.count("book", "事", "こと"))
        assertEquals(BookUses(2, "する"), counts.count("book", "為る", "する"))
        assertEquals(BookUses(4, "こと"), counts.count("book", "こと", "こと"))
        assertEquals(BookUses(0, "猫"), counts.count("book", "猫", "ねこ"))
    }

    @Test
    fun aBookWithoutKeptWordsHasNoCount_andIsLookedForAgainOnceGraded() = runBlocking {
        var graded = false
        var loads = 0
        val counts = BookWordCounts({ loads++; if (graded) words else null }, Dispatchers.Unconfined)

        assertNull(counts.count("book", "猫"))
        graded = true
        assertEquals(1, counts.count("book", "猫")?.count)
        assertEquals(2, loads)
    }

    @Test
    fun readsTheOpenBooksWordsOnce_andAnotherBooksWhenItOpens() = runBlocking {
        val loaded = mutableListOf<String>()
        val other = BookWords(listOf("猫"), intArrayOf(1), listOf(shortArrayOf(1, 2)))
        val counts = BookWordCounts({ hash -> loaded += hash; if (hash == "a") words else other }, Dispatchers.Unconfined)

        counts.count("a", "猫")
        counts.count("a", "食べる")
        assertEquals(2, counts.count("b", "猫")?.count)
        assertEquals(listOf("a", "b"), loaded)
    }

    @Test
    fun readsTheWordsAgainOnceTheBookIsGradedAgain() = runBlocking {
        var version = 0L
        var current = words
        val counts = BookWordCounts({ current }, Dispatchers.Unconfined, version = { version })

        assertEquals(1, counts.count("book", "猫")?.count)
        current = BookWords(listOf("猫"), intArrayOf(1), listOf(shortArrayOf(1, 2, 3)))
        assertEquals(1, counts.count("book", "猫")?.count)
        version++
        assertEquals(3, counts.count("book", "猫")?.count)
    }
}
