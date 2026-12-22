package app.honmani.reader.ui.words

import app.honmani.reader.data.words.MangaPlace
import app.honmani.reader.data.words.WordLookupEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OpenInBookTest {
    private fun books(vararg ids: Long) = OpenablePlaces(bookIds = ids.toSet())

    private fun lookup(bookId: Long?, at: Long, sentence: String = "猫が鳴いた。", position: Long? = null, manga: MangaPlace? = null) =
        WordLookupEntity(
            wordId = 1, surface = "猫", sentence = sentence, surfaceStart = 0, surfaceEnd = 1, bookId = bookId, lookedUpAt = at,
            position = position, manga = manga,
        )

    @Test
    fun opensTheBookOfTheLatestSentenceInTheLibrary() {
        val lookups = listOf(lookup(1, at = 10), lookup(2, at = 30), lookup(3, at = 20))
        assertEquals(WordPlace.Book(2, null), OpenInBook.placeOf(lookups, books(1, 2, 3)))
        // The latest book was removed: the next latest still in the library.
        assertEquals(WordPlace.Book(3, null), OpenInBook.placeOf(lookups, books(1, 3)))
    }

    @Test
    fun opensAtTheLatestLookupWithAPlace() {
        val lookups = listOf(lookup(1, at = 10, position = 100), lookup(2, at = 20, position = 200), lookup(3, at = 30))
        assertEquals(WordPlace.Book(2, 200), OpenInBook.placeOf(lookups, books(1, 2, 3)))
        // Its book was removed: the next one with a place.
        assertEquals(WordPlace.Book(1, 100), OpenInBook.placeOf(lookups, books(1, 3)))
        // None with a place left: the latest book, where the reader left it.
        assertEquals(WordPlace.Book(3, null), OpenInBook.placeOf(lookups, books(3)))
    }

    @Test
    fun nothingWithoutABookInTheLibrary() {
        assertNull(OpenInBook.placeOf(emptyList(), books(1)))
        assertNull(OpenInBook.placeOf(listOf(lookup(null, at = 10, position = 5)), books(1)))
        assertNull(OpenInBook.placeOf(listOf(lookup(4, at = 10, position = 5)), books(1)))
        assertNull(OpenInBook.placeOf(listOf(lookup(1, at = 10, sentence = " ", position = 5)), books(1)))
    }

    @Test
    fun aMangaPageOpensWhileItsChapterIsOnTheDevice() {
        val page = MangaPlace("yotsuba", "1", 12)
        val lookups = listOf(lookup(1, at = 10, position = 100), lookup(null, at = 20, manga = page))
        val both = OpenablePlaces(setOf(1), setOf("yotsuba" to "1"))
        assertEquals(WordPlace.Manga(page), OpenInBook.placeOf(lookups, both))
        // The book was read later: it wins.
        assertEquals(WordPlace.Book(1, 300), OpenInBook.placeOf(lookups + lookup(1, at = 30, position = 300), both))
        // The chapter was deleted: the book's place is left.
        assertEquals(WordPlace.Book(1, 100), OpenInBook.placeOf(lookups, books(1)))
    }

    @Test
    fun aSentenceLookedUpAgainIsShownOnceAtItsLatestLookup() {
        val lookups = listOf(lookup(1, at = 30), lookup(2, at = 20, sentence = "犬と猫。"), lookup(1, at = 10))
        assertEquals(listOf(30L, 20L), distinctSentences(lookups).map { it.lookedUpAt })
    }
}
