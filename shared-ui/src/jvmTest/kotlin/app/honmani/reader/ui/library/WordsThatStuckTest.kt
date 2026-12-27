package app.honmani.reader.ui.library

import app.honmani.reader.data.words.WordEntity
import app.honmani.reader.data.words.WordProgress
import app.honmani.reader.data.words.WordStep
import org.junit.Assert.assertEquals
import org.junit.Test

class WordsThatStuckTest {
    private fun word(id: Long, expression: String, ignored: Boolean = false) = WordEntity(
        id = id, expression = expression, reading = "", gloss = "", ignored = ignored, lookupCount = 1, firstLookedUpAt = 1,
        lastLookedUpAt = 1, rankKey = 0.0, lastSentence = "", lastSurfaceStart = 0, lastSurfaceEnd = 0,
    )

    @Test
    fun theBestKeptComeFirst_andWordsStillBeingForgottenStayOut() {
        val words = listOf(word(1, "手袋"), word(2, "子狐"), word(3, "帽子屋"), word(4, "は"), word(5, "名前", ignored = true), word(6, "雪"))
        fun step(steps: Int) = WordStep(steps, reads = 9, lookups = 1, learned = false)
        val progress = mapOf(
            1L to step(WordProgress.FAMILIAR), 2L to step(WordProgress.KNOWN), 3L to step(WordProgress.KNOWN),
            4L to step(WordProgress.KNOWN), 5L to step(WordProgress.KNOWN), 6L to step(2),
        )
        assertEquals(listOf("帽子屋", "子狐", "手袋"), WordsThatStuck.of(words, progress))
        assertEquals(emptyList<String>(), WordsThatStuck.of(words, emptyMap()))

        // A word without kanji only fills up a short list.
        val withKana = words + word(7, "びっくり")
        val kept = progress + (7L to step(WordProgress.KNOWN))
        assertEquals(listOf("帽子屋", "子狐", "手袋"), WordsThatStuck.of(withKana, kept))
        assertEquals(listOf("帽子屋", "子狐", "びっくり"), WordsThatStuck.of(withKana, kept - 1L))
    }
}
