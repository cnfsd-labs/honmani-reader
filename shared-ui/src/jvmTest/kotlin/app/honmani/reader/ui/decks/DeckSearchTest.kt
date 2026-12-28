package app.honmani.reader.ui.decks

import app.honmani.reader.data.decks.DeckCard
import org.junit.Assert.assertEquals
import org.junit.Test

class DeckSearchTest {
    private val cards = listOf(DeckCard("凄い", "すごい", "wonderful, great"), DeckCard("食べる", "たべる", "to eat"), DeckCard("空", "そら", "sky"))

    private fun search(query: String) = searchDeck(cards, query).map { it.expression }

    @Test
    fun wholeWordsComeBeforePartsOfOthers() {
        assertEquals(listOf("食べる", "凄い"), search("Eat"))
        assertEquals(listOf("空"), search("そら"))
        assertEquals(listOf("食べる"), search("食"))
        assertEquals(cards.map { it.expression }, search(" "))
        assertEquals("not a pattern", emptyList<String>(), search("(e"))
    }

    @Test
    fun aReadingIsFoundInLatinLetters() {
        assertEquals(listOf("空"), search("sora"))
        assertEquals(listOf("凄い"), search("sugo"))
        assertEquals(emptyList<String>(), search("mizu"))
    }
}
