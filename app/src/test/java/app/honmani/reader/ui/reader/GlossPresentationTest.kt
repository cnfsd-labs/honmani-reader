package app.honmani.reader.ui.reader

import app.honmani.reader.lookup.GlossItem
import app.honmani.reader.lookup.GlossLine
import app.honmani.reader.lookup.GlossStyle
import org.junit.Assert.assertEquals
import org.junit.Test

class GlossPresentationTest {
    private fun line(text: String, marker: String? = null, depth: Int = 0, style: GlossStyle = GlossStyle.GLOSS) =
        GlossLine(listOf(GlossItem.Text(text)), style = style, depth = depth, marker = marker)

    @Test
    fun meaningsWithExamplesAreSetApart() {
        val lines = listOf(
            line("to eat", marker = "1.", depth = 1),
            line("ご飯を食べる", depth = 1, style = GlossStyle.EXAMPLE),
            line("to eat rice", depth = 1, style = GlossStyle.TRANSLATION),
            line("to live on", marker = "2.", depth = 1),
            line("to make a living", marker = "3.", depth = 1),
        )
        // Every meaning but the first, also one that follows a single-line meaning.
        assertEquals(setOf(3, 4), senseGaps(lines))
    }

    @Test
    fun aPlainNumberedListStaysCompact() {
        val lines = listOf(line("to eat", marker = "1."), line("to live on", marker = "2."))
        assertEquals(emptySet<Int>(), senseGaps(lines))
    }

    @Test
    fun onlyTheOutermostMeaningsAreSetApart() {
        val lines = listOf(
            line("a", marker = "①", depth = 1),
            line("a1", marker = "(1)", depth = 2),
            line("a2", marker = "(2)", depth = 2),
            line("b", marker = "②", depth = 1),
        )
        assertEquals(setOf(3), senseGaps(lines))
    }

    @Test
    fun oneMeaningOrNoMarkersHaveNoGaps() {
        assertEquals(emptySet<Int>(), senseGaps(listOf(line("to eat"), line("ご飯を食べる", style = GlossStyle.EXAMPLE))))
        assertEquals(emptySet<Int>(), senseGaps(listOf(line("to eat", marker = "1."), line("note", style = GlossStyle.NOTE))))
        assertEquals(emptySet<Int>(), senseGaps(emptyList()))
    }
}
