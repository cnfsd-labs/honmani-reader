package app.honmani.reader.ui.reader

import app.honmani.reader.data.library.Around
import app.honmani.reader.data.library.BookText
import app.honmani.reader.data.library.BookmarkEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BookPlaceTest {
    @Test
    fun theSliderMapsToCharactersAndBack() {
        assertEquals(0L, BookPlace.charactersAt(0f, 24_847))
        assertEquals(24_847L, BookPlace.charactersAt(1f, 24_847))
        assertEquals(10_436L, BookPlace.charactersAt(0.42f, 24_847))
        assertEquals(24_847L, BookPlace.charactersAt(3f, 24_847))
        assertEquals(0L, BookPlace.charactersAt(0.5f, 0))
        assertEquals(0.5f, BookPlace.fraction(50, 100), 1e-6f)
        assertEquals(0f, BookPlace.fraction(5, 0), 0f)
        assertEquals(1f, BookPlace.fraction(500, 100), 0f)
    }

    @Test
    fun percentIsRoundedDownAndKeptInRange() {
        assertEquals(42, BookPlace.percent(10_436, 24_847))
        assertEquals(0, BookPlace.percent(5, 0))
        assertEquals(100, BookPlace.percent(200, 100))
        // Rounded as on the cover, but never done too early.
        assertEquals(81, BookPlace.percent(3_684, 4_573))
        assertEquals(99, BookPlace.percent(9_999, 10_000))
    }

    @Test
    fun theDefaultNameIsTheFirstTwentyCharactersWithBlanksTidied() {
        assertEquals("吾輩は猫である。 名前はまだ無い。", BookPlace.defaultName("  吾輩は猫である。\n  名前はまだ無い。"))
        assertEquals("あ".repeat(20), BookPlace.defaultName("あ".repeat(50)))
        // Not cut inside a surrogate pair.
        assertEquals("\uD842\uDFB7".repeat(20), BookPlace.defaultName("\uD842\uDFB7".repeat(30)))
        assertNull(BookPlace.defaultName(" \n "))
    }

    @Test
    fun thePreviewIsTheTextAfterThePlaceElseBeforeIt() {
        assertEquals("名前はまだ無い。", BookPlace.preview(Around("吾輩は猫である。", "名前はまだ無い。")))
        // At the end of a paragraph nothing follows on the line: the text before it shows.
        assertEquals("吾輩は猫である。", BookPlace.preview(Around("吾輩は猫である。", "")))
        assertEquals("あ".repeat(20), BookPlace.preview(Around("", "あ".repeat(40))))
        assertNull(BookPlace.preview(Around(" ", "\n")))
        assertNull(BookPlace.preview(null))
    }

    @Test
    fun theBookmarkHereIsTheOneAtExactlyThatPlace() {
        fun bookmark(id: Long, characters: Long) =
            BookmarkEntity(id = id, contentHash = "h", name = "b$id", characters = characters, total = 1_000, createdAt = 0)
        val bookmarks = listOf(bookmark(1, 120), bookmark(2, 480))
        assertEquals(2L, BookPlace.bookmarkAt(bookmarks, 480)?.id)
        assertNull(BookPlace.bookmarkAt(bookmarks, 479))
        assertNull(BookPlace.bookmarkAt(bookmarks, 481))
        assertNull(BookPlace.bookmarkAt(emptyList(), 0))
    }

    @Test
    fun aListStartsAtThePlaceTheReaderPassedLast() {
        val places = listOf(100L, 500L, 500L, 2_000L)
        assertEquals(0, BookPlace.lastPassed(places, 100))
        assertEquals(0, BookPlace.lastPassed(places, 499))
        assertEquals(2, BookPlace.lastPassed(places, 500))
        assertEquals(3, BookPlace.lastPassed(places, 90_000))
        assertNull(BookPlace.lastPassed(places, 99))
        assertNull(BookPlace.lastPassed(places, null))
        assertNull(BookPlace.lastPassed(emptyList(), 10))
    }

    @Test
    fun aNewBookmarkIsNamedAfterTheTextAtItsPlace() {
        val text = BookText(listOf("吾輩は猫である。名前はまだ無い。"))
        val bookmark = BookPlace.newBookmark("hash", text, characters = 7, fallbackName = "Bookmark at 50%", now = 5)
        assertEquals(text.total.toLong(), bookmark.total)
        assertEquals(7L, bookmark.characters)
        assertEquals(text.around(7)!!.after.trim(), bookmark.name)
        // At the very end nothing follows.
        assertEquals("Bookmark at 100%", BookPlace.newBookmark("hash", text, text.total.toLong(), "Bookmark at 100%", 5).name)
    }

    @Test
    fun whatIsLeftOfAChapter() {
        val place = MenuPlace(0, 3_000, chapters = listOf(0, 1_000, 2_500))
        assertEquals(400L, place.leftInChapter(600))
        // The first character of a chapter has all of it ahead.
        assertEquals(1_500L, place.leftInChapter(1_000))
        assertEquals(100L, place.leftInChapter(2_900))
        assertNull(MenuPlace(0, 3_000).leftInChapter(100))
    }
}
