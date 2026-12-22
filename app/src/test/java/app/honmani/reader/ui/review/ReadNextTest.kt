package app.honmani.reader.ui.review

import app.honmani.reader.ui.library.LibraryBook
import app.honmani.reader.ui.library.LibraryUiState
import app.honmani.reader.ui.library.readNext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReadNextTest {
    private val book = LibraryBook(id = 7, title = "こころ", author = null, cover = null, progress = 0.4f)

    @Test
    fun theBookReadLastComesFirst() {
        assertEquals(ReadNext.Continue(7, "こころ"), LibraryUiState(books = listOf(book), totalBooks = 1, lastBook = book).readNext())
    }

    @Test
    fun withoutABookBeingRead_theSampleOrTheLibrary() {
        assertEquals(ReadNext.Sample, LibraryUiState(books = emptyList(), totalBooks = 0).readNext())
        assertEquals(ReadNext.Library, LibraryUiState(books = listOf(book), totalBooks = 1).readNext())
    }

    @Test
    fun nothingWhileTheLibraryLoads() {
        assertNull(LibraryUiState().readNext())
    }
}
