package app.honmani.reader.data.words

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WelcomeBackTest {
    private val today = LocalDate.of(2026, 12, 26)
    private val words = List(6) {
        WordEntity(
            id = it + 1L, expression = "語$it", reading = "", gloss = "", lookupCount = 1, firstLookedUpAt = 1, lastLookedUpAt = 1,
            rankKey = 0.0, lastSentence = "", lastSurfaceStart = 0, lastSurfaceEnd = 0,
        )
    }

    private fun after(days: Long, words: List<WordEntity> = this.words) =
        WelcomeBack.of(listOf(today.minusDays(40), today.minusDays(days)), today, "寒い冬が\n北方から。", words)

    @Test
    fun aBookLeftForDaysIsRecalled() {
        val back = after(12)!!
        assertEquals(12, back.days)
        assertEquals("寒い冬が 北方から。", back.sentence)
        assertEquals(WelcomeBack.MAX_WORDS, back.words.size)
    }

    @Test
    fun aBookReadLatelyIsNot() {
        assertNull(after(0))
        assertNull(after(2))
        assertNull(WelcomeBack.of(emptyList(), today, "", words))
    }

    @Test
    fun withoutLookupsThereIsNothingToTell() = assertNull(after(12, emptyList()))
}
