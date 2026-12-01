package app.honmani.reader.data.difficulty

import app.honmani.reader.lookup.WordClass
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

        assertEquals(BookUses(5, "こと"), counts.count("book", "事", "こと", usuallyKana = true))
        assertEquals(BookUses(2, "する"), counts.count("book", "為る", "する", usuallyKana = true))
        assertEquals(BookUses(4, "こと"), counts.count("book", "こと", "こと"))
        assertEquals(BookUses(0, "猫"), counts.count("book", "猫", "ねこ"))
    }

    @Test
    fun aKanjiWordNotUsuallyInKanaLeavesOutItsReadingsUsesInKana() = runBlocking {
        // はし in the book is mostly 箸 or 端, not 橋.
        val book = BookWords(listOf("橋", "はし"), intArrayOf(1, 1), listOf(shortArrayOf(1, 2), shortArrayOf(3, 4, 5)))
        val counts = BookWordCounts({ book }, Dispatchers.Unconfined)

        assertEquals(BookUses(2, "橋"), counts.count("book", "橋", "はし"))
        assertEquals(BookUses(3, "はし"), counts.count("book", "はし", "はし"))
    }

    @Test
    fun anInflectingWordCountsAllForms_andIsSearchedByItsStem() = runBlocking {
        val book = BookWords(
            keys = listOf("食べる", "書く", "高い", "勉強", "為る", "する", "見る"),
            ranks = IntArray(7) { 1 },
            positions = List(7) { shortArrayOf(1) },
        )
        val counts = BookWordCounts({ book }, Dispatchers.Unconfined)

        assertEquals(BookUses(1, "食べ", allForms = true), counts.count("book", "食べる", "たべる", wordClasses = WordClass.V1))
        assertEquals(BookUses(1, "書", allForms = true), counts.count("book", "書く", "かく", wordClasses = WordClass.V5))
        assertEquals(BookUses(1, "高", allForms = true), counts.count("book", "高い", "たかい", wordClasses = WordClass.ADJ_I))
        // A noun that takes する is counted and searched as written.
        assertEquals(BookUses(1, "勉強"), counts.count("book", "勉強", "べんきょう", wordClasses = WordClass.VS))
        // A stem of a single kana (す) would be in too many words: the word as written then.
        assertEquals(BookUses(1, "する", allForms = true), counts.count("book", "する", "する", wordClasses = WordClass.VS))
        assertEquals(BookUses(0, "猫"), counts.count("book", "猫", "ねこ", wordClasses = 0))
    }

    @Test
    fun theStemLeavesTheInflectingEndingOut() {
        assertEquals(2, BookWordCounts.endingOf("勉強する", WordClass.VS))
        assertEquals(0, BookWordCounts.endingOf("勉強", WordClass.VS))
        assertEquals(1, BookWordCounts.endingOf("来る", WordClass.VK))
        assertEquals(0, BookWordCounts.endingOf("猫", 0))
        assertEquals("勉強", BookWordCounts.stemOrForm("勉強する", 2))
        assertEquals("ある", BookWordCounts.stemOrForm("ある", 1))
        assertEquals("来", BookWordCounts.stemOrForm("来る", 1))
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
