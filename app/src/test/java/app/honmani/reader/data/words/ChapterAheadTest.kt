package app.honmani.reader.data.words

import app.honmani.reader.data.difficulty.BookWords
import org.junit.Assert.assertEquals
import org.junit.Test

class ChapterAheadTest {
    private val p = BookWords.POSITIONS

    @Test
    fun fromTheReadingPointToTheEndOfItsChapter() {
        // Four chapters of 10,000 characters: 2,500 steps each.
        val lengths = List(4) { 10_000 }
        assertEquals(3000..4999, ChapterAhead.of(lengths, 3000))
        // At a chapter's first character, that chapter.
        assertEquals(5000..7499, ChapterAhead.of(lengths, 5000))
        // In the last chapter, to the end of the book.
        assertEquals(8000..p, ChapterAhead.of(lengths, 8000))
    }

    @Test
    fun theLastPageOfAChapterReachesIntoTheNext() {
        // 1,000 characters (500 steps) left of chapter one: the second chapter too.
        val lengths = listOf(10_000, 10_000)
        assertEquals(4500..p, ChapterAhead.of(lengths, 4500))
        // A title page and a short preface are passed until enough is ahead.
        val book = listOf(100, 500, 1_000, 18_400)
        assertEquals(0..p, ChapterAhead.of(book, 0))
    }

    @Test
    fun aWordAtAChaptersLastCharacterIsInIt_theNextChaptersFirstIsNot() {
        val lengths = listOf(3_000, 7_000)
        val range = ChapterAhead.of(lengths, 0)
        fun step(offset: Int) = (offset.toDouble() / 10_000 * p).toInt()
        assertEquals(true, step(2_999) in range)
        assertEquals(false, step(3_000) in range)
    }

    @Test
    fun anUnreadableBookIsReadFromThePointToTheEnd() {
        assertEquals(1234..p, ChapterAhead.of(emptyList(), 1234))
        assertEquals(p..p, ChapterAhead.of(listOf(5_000, 5_000), p))
    }

    @Test
    fun theKindTellsAChapterFromTheRestOfTheBookAndAFinishedBook() {
        assertEquals(Ahead.CHAPTER, ChapterAhead.kind(listOf(10_000, 10_000), 3000))
        // No chapter lengths: the range runs to the end of the book.
        assertEquals(Ahead.REST_OF_BOOK, ChapterAhead.kind(emptyList(), 3000))
        assertEquals(3000..p, ChapterAhead.of(emptyList(), 3000))
        assertEquals(Ahead.END_OF_BOOK, ChapterAhead.kind(listOf(10_000), p))
    }
}
