package app.honmani.reader.sharedui.app

import app.honmani.reader.data.HonmaniDatabase
import app.honmani.reader.data.createDesktop
import app.honmani.reader.data.library.BookEntity
import app.honmani.reader.data.library.BookFormat
import app.honmani.reader.ui.reader.LibraryMessage
import app.honmani.reader.ui.reader.TtuLibrary
import app.honmani.reader.ui.reader.TtuPage
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class BookOpenerTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private val database by lazy { HonmaniDatabase.createDesktop(File(tempFolder.root, "test.db")) }
    private val library = TtuLibrary(pageTimeoutMs = 2_000, importTimeoutMs = 2_000)
    private val scripts = mutableListOf<String>()

    /** Answers every "ensure" with the next id, as ttu does for a book it takes in. */
    private var nextId = 1L
    private val page = object : TtuPage {
        override fun evaluate(script: String) {
            scripts += script
            val request = Regex("\"requestId\":(\\d+)").find(script)?.groupValues?.get(1)?.toLong() ?: return
            library.onMessage(LibraryMessage.Ready(request, nextId++, "title in ttu"))
        }

        override fun load(path: String) = Unit
    }

    @After
    fun close() = database.close()

    private suspend fun add(name: String): BookEntity {
        val book = BookEntity(contentHash = name, title = name, author = null, fileName = "$name.epub", format = BookFormat.EPUB, addedAt = 1)
        return book.copy(id = database.bookDao().insert(book))
    }

    @Test
    fun aSecondNewBookGetsItsOwnIdAndTheFirstKeepsIts() {
        runBlocking {
            library.attach(page)
            val opener = BookOpener(database.bookDao(), library, now = { 42 })
            val first = opener.prepare(add("a"))
            val second = opener.prepare(add("b"))

            assertEquals(1L, first.ttuId)
            assertEquals(2L, second.ttuId)
            assertEquals(42L, second.lastOpenedAt)
            assertEquals(first.id, database.bookDao().findByTtuId(1)?.id)
            assertEquals(second.id, database.bookDao().findByTtuId(2)?.id)
            assertTrue("ttu must keep the first book", scripts.last().contains("\"keepIds\":[1]"))
        }
    }

    @Test
    fun anIdTtuGivesToAnotherBookNoLongerBelongsToTheOldOne() {
        runBlocking {
            library.attach(page)
            val opener = BookOpener(database.bookDao(), library)
            val first = opener.prepare(add("a"))
            nextId = 1
            val second = opener.prepare(add("b"))
            assertEquals(second.id, database.bookDao().findByTtuId(1)?.id)
            assertNull(database.bookDao().observeAll().first().single { it.id == first.id }.ttuId)
        }
    }
}
