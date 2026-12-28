package app.honmani.reader.ui.words

import app.honmani.reader.data.words.WordEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class WordSortTest {
    private fun word(
        expression: String,
        reading: String = expression,
        first: Long = 0,
        last: Long = 0,
        learnedAt: Long? = null,
        furigana: String = "",
    ) = WordEntity(
        id = expression.hashCode().toLong(),
        expression = expression,
        reading = reading,
        gloss = "",
        lookupCount = 1,
        firstLookedUpAt = first,
        lastLookedUpAt = last,
        rankKey = 0.0,
        lastSentence = "",
        lastSurfaceStart = 0,
        lastSurfaceEnd = 0,
        learnedAt = learnedAt,
        furigana = furigana,
    )

    private fun names(words: List<WordEntity>) = words.map { it.expression }

    @Test
    fun aStoredOrderCountsOnlyForAListThatOffersIt() {
        assertEquals(WordSort.NEWEST, WordSort.stored(WordFilter.LEARNING, "NEWEST"))
        assertEquals(WordSort.RECENT, WordSort.stored(WordFilter.KNOWN, "RECENT"))
        assertEquals(null, WordSort.stored(WordFilter.KNOWN, "NEWEST"))
        assertEquals(null, WordSort.stored(WordFilter.LEARNING, "nonsense"))
        assertEquals(null, WordSort.stored(WordFilter.LEARNING, null))
    }

    @Test
    fun priorityKeepsTheOrderGiven() {
        val words = listOf(word("c"), word("a"), word("b"))
        assertEquals(listOf("c", "a", "b"), names(sortWords(words, WordSort.PRIORITY)))
    }

    @Test
    fun newestAndOldestOrderByTheFirstLookup() {
        val words = listOf(word("mid", first = 20), word("old", first = 10), word("new", first = 30))
        assertEquals(listOf("new", "mid", "old"), names(sortWords(words, WordSort.NEWEST)))
        assertEquals(listOf("old", "mid", "new"), names(sortWords(words, WordSort.OLDEST)))
    }

    @Test
    fun theSoonestReviewComesFirstAndWordsWithoutOneLast() {
        val due = mapOf("late" to 30L, "soon" to 10L)
        assertEquals(listOf("soon", "late", "none"), names(sortWords(listOf(word("none"), word("late"), word("soon")), WordSort.NEXT_REVIEW) { due[it.expression] }))
    }

    @Test
    fun readingOrdersByKanaNotByTheKanjiCodePoint() {
        // By code point 猫 (U+732B) would come before 犬 (U+72AC); by reading ねこ comes after いぬ.
        val words = listOf(word("猫", "ねこ"), word("犬", "いぬ"), word("鳥", "とり"), word("あ", "あ"))
        assertEquals(listOf("あ", "犬", "鳥", "猫"), names(sortWords(words, WordSort.READING)))
    }

    @Test
    fun readingTreatsKatakanaAsHiraganaAndUsesTheReadersOwnCorrection() {
        val words = listOf(
            word("ビール", "ビール"),
            word("あさ", "あさ"),
            // The dictionary reading is かわ but the reader corrected it to さん: it sorts under さ, before び.
            word("山", "かわ", furigana = "山[さん]"),
        )
        assertEquals(listOf("あさ", "山", "ビール"), names(sortWords(words, WordSort.READING)))
    }

    @Test
    fun aWordWithoutReadingSortsByItsWritingAndTiesKeepTheIncomingOrder() {
        val words = listOf(word("い", reading = ""), word("あ", reading = ""))
        assertEquals(listOf("あ", "い"), names(sortWords(words, WordSort.READING)))
        val same = listOf(word("x", first = 5), word("y", first = 5), word("z", first = 5))
        assertEquals(listOf("x", "y", "z"), names(sortWords(same, WordSort.NEWEST)))
    }

    @Test
    fun recentOrdersByWhenAWordBecameKnownOrWasLastLookedUp() {
        val words = listOf(
            word("learned-old", learnedAt = 100, last = 900),
            word("bulk-recent", last = 500),
            word("learned-new", learnedAt = 700, last = 50),
        )
        assertEquals(listOf("learned-new", "bulk-recent", "learned-old"), names(sortWords(words, WordSort.RECENT)))
    }

    @Test
    fun eachListStartsWithItsOwnOrderAndOffersOnlyOrdersThatMakeSenseThere() {
        assertEquals(WordSort.PRIORITY, WordSort.default(WordFilter.LEARNING))
        assertEquals(WordSort.READING, WordSort.default(WordFilter.KNOWN))
        assertEquals(false, WordSort.RECENT in WordSort.options(WordFilter.LEARNING))
        assertEquals(false, WordSort.PRIORITY in WordSort.options(WordFilter.KNOWN))
    }
}
