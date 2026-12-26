package app.honmani.reader.data.words

import app.honmani.reader.data.difficulty.BookWords
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BookRoadTest {
    /** 5,000 common words all through the book, and a rare one 500 times between [from] and [to]. */
    private fun book(from: Int, to: Int) = BookWords(
        keys = listOf("人", "魑魅"),
        ranks = intArrayOf(10, 60_000),
        positions = listOf(
            ShortArray(5_000) { (it * 2).toShort() },
            ShortArray(500) { (from + it * (to - from) / 500).toShort() },
        ),
    )

    @Test
    fun theHardPartIsWhereTheRareWordsAre() {
        val road = BookRoad.of(book(6_000, 7_000), WordKnowledge.EMPTY)!!
        assertEquals(BookRoad.STEPS, road.heights.size)
        assertEquals(0.65f, road.steepest, 0.04f)
        assertEquals(0f, road.heights.first(), 0f)
        assertFalse(road.even)
        assertFalse(road.hardStart)
    }

    @Test
    fun aHardStartIsTold() {
        assertTrue(BookRoad.of(book(0, 1_200), WordKnowledge.EMPTY)!!.hardStart)
    }

    @Test
    fun rareWordsAllOverMakeAnEvenRoad() {
        val road = BookRoad.of(book(0, 10_000), WordKnowledge.EMPTY)!!
        assertTrue(road.even)
        assertFalse(road.hardStart)
    }

    @Test
    fun aShortTextHasNoRoad() {
        val short = BookWords(listOf("人"), intArrayOf(10), listOf(ShortArray(100) { it.toShort() }))
        assertNull(BookRoad.of(short, WordKnowledge.EMPTY))
    }
}
