package app.honmani.reader.ui.reader

import app.honmani.reader.lookup.LookupResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class WholeWordTest {
    /** What is looked up first for a tap at [index] of a sentence whose words begin at [starts]. */
    private fun lookedUp(sentence: String, index: Int, starts: List<Int>): String? = runBlocking {
        var first: String? = null
        val words = WholeWord(
            wordStart = { _, at -> starts.last { it <= at }.takeIf { it != at } },
            lookup = { text, _ ->
                first = first ?: text
                LookupResult(emptyList())
            },
        )
        words.of(TapLookup(sentence.substring(index), sentence, index))
        first
    }

    @Test
    fun aSignThatDrawsOutAWordIsNotLookedUpByItself() {
        assertEquals("すごいー", lookedUp("すごいー", 3, listOf(0)))
        assertEquals("the word before is a single letter", "えーと", lookedUp("えーと", 1, listOf(0, 1)))
        assertEquals("nothing before it", null, lookedUp("…ーあ", 1, listOf(0, 1)))
    }
}
