package app.honmani.reader.ui.words

import app.honmani.reader.data.words.WordEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class RecentWordsTest {
    private fun word(expression: String, at: Long, lookups: Int = 1) = WordEntity(
        expression = expression, reading = expression, gloss = "", lookupCount = lookups, firstLookedUpAt = at,
        lastLookedUpAt = at, rankKey = 0.0, lastSentence = "", lastSurfaceStart = 0, lastSurfaceEnd = 0,
    )

    @Test
    fun theNewestComeFirst_withoutLooseKanaAndWordsNeverLookedUp() {
        val words = listOf(word("猫", 1), word("は", 5), word("木", 3), word("ねこ", 4), word("犬", 9, lookups = 0))
        assertEquals(listOf("ねこ", "木", "猫"), recentlyLookedUp(words).map { it.expression })
    }
}
