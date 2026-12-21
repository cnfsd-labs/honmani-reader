package app.honmani.reader.sharedui.app

import app.honmani.reader.data.library.BookDao
import app.honmani.reader.data.library.BookEntity
import app.honmani.reader.data.library.bookFileName
import app.honmani.reader.ui.reader.TtuBook
import app.honmani.reader.ui.reader.TtuLibrary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Gets a book of the library ready in ttu, which keeps its own copy and its own ids. */
internal class BookOpener(
    private val books: BookDao,
    private val ttuLibrary: TtuLibrary,
    private val now: () -> Long = System::currentTimeMillis,
) {
    /** Imports [book] into ttu if it is not there; returns it with the id ttu has it under. */
    suspend fun prepare(book: BookEntity): BookEntity {
        val opened = now()
        val keepIds = withContext(Dispatchers.IO) {
            books.setLastOpened(book.id, opened)
            books.ttuIdsExcept(book.id)
        }
        val ttuId = book.ttuId
        val ttuTitle = book.ttuTitle
        val ensured = ttuLibrary.ensure(
            known = if (ttuId != null && ttuTitle != null) TtuBook(ttuId, ttuTitle) else null,
            url = TtuLibrary.BOOK_FILES_PATH + book.fileName,
            fileName = bookFileName(book.title, book.format),
            keepIds = keepIds,
            titleSuffix = " (${book.id})",
        )
        withContext(Dispatchers.IO) {
            books.setTtuBook(book.id, ensured.id, ensured.title)
            books.forgetTtuBookExcept(ensured.id, book.id)
        }
        return book.copy(ttuId = ensured.id, ttuTitle = ensured.title, lastOpenedAt = opened)
    }
}
