package app.honmani.reader.data.stats

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SealTextTest {
    @Test
    fun numbersAreWrittenInKanji() {
        val expected = mapOf(
            1L to "一", 7L to "七", 10L to "十", 25L to "二十五", 100L to "百", 250L to "二百五十", 365L to "三百六十五", 1_000L to "千",
            5_000L to "五千", 10_000L to "一万", 15_000L to "一万五千", 100_000L to "十万", 250_000L to "二十五万", 1_000_000L to "百万", 5_000_000L to "五百万",
        )
        for ((number, kanji) in expected) assertEquals(kanji, SealText.kanji(number))
    }

    @Test
    fun aSealHasEvenColumns() {
        assertEquals(listOf("十冊"), SealText.columns("十冊"))
        assertEquals(listOf("一万", "字"), SealText.columns("一万字"))
        assertEquals(listOf("時速", "五千"), SealText.columns("時速五千"))
        assertEquals(listOf("二十五", "万字"), SealText.columns("二十五万字"))
        assertEquals(listOf("三百六", "十五日"), SealText.columns("三百六十五日"))
    }

    @Test
    fun everyMilestoneFitsASealAndCanBeRead() {
        for ((kind, goals) in Progression.TIERS) for (goal in goals) {
            val columns = SealText.columns(SealText.of(kind, goal))
            assertTrue("$kind $goal: $columns", columns.size <= 2 && columns.all { it.length in 1..3 })
            assertTrue("$kind $goal has a reading", SealText.reading(SealText.of(kind, goal)).orEmpty().length >= 3)
        }
    }
}
