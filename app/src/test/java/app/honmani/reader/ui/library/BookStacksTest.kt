package app.honmani.reader.ui.library

import app.honmani.reader.data.library.SeriesTitle
import app.honmani.reader.data.settings.ShelfStacks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BookStacksTest {
    private fun book(id: Long, title: String, opened: Long? = null, finished: Boolean = false, folder: Long? = null) = LibraryBook(
        id = id, title = title, author = "作者", cover = null, progress = if (finished) 1f else 0f,
        status = if (finished) ReadingStatus.FINISHED else if (opened != null) ReadingStatus.READING else ReadingStatus.NOT_STARTED,
        folderId = folder, lastOpenedAt = opened,
    )

    private fun shelf(books: List<LibraryBook>, stacks: ShelfStacks = ShelfStacks.FOLDERS_AND_SERIES, apart: Set<String> = emptySet(), folders: Map<Long, String> = mapOf(9L to "ミステリー")) =
        BookStacks.of(books, folders, SeriesTitle.seriesOf(books.map { SeriesTitle.Title(it.id, it.title, it.author) }), stacks, apart)

    private val books = listOf(
        book(3, "狼と香辛料 3"), book(1, "こころ"), book(2, "狼と香辛料 2", opened = 20), book(4, "狼と香辛料 1", opened = 10, finished = true),
        book(5, "点と線", folder = 9), book(6, "砂の器", folder = 9),
    )

    @Test
    fun aSeriesAndAFolderEachStandWhereTheirFirstBookWould() {
        val (series, single, folder) = shelf(books)
        series as ShelfItem.Stack
        assertEquals("狼と香辛料", series.name)
        assertEquals(listOf(4L, 2L, 3L), series.books.map { it.id })
        assertEquals("2", series.volume)
        assertEquals(1, series.finished)
        assertNull(series.folderId)
        assertEquals(1L, (single as ShelfItem.Single).book.id)
        folder as ShelfItem.Stack
        assertEquals("ミステリー" to 9L, folder.name to folder.folderId)
        assertNull(folder.volume)
    }

    @Test
    fun theReaderDecidesWhatIsStacked() {
        assertEquals(6, shelf(books, ShelfStacks.OFF).size)
        assertEquals(listOf(9L), shelf(books, ShelfStacks.FOLDERS).filterIsInstance<ShelfItem.Stack>().map { it.folderId })
        val key = BookStacks.seriesKey((shelf(books).first() as ShelfItem.Stack).key)!!
        assertEquals(5, shelf(books, apart = setOf(key)).size)
        // A folder is no series to take apart.
        assertNull(BookStacks.seriesKey((shelf(books).last() as ShelfItem.Stack).key))
    }

    @Test
    fun theVolumeOnTopIsTheOneToGoOnWith() {
        fun current(vararg books: LibraryBook) = BookStacks.currentOf(books.toList()).id
        val one = book(1, "1", opened = 5, finished = true)
        assertEquals(1L, current(book(1, "1"), book(2, "2")))
        assertEquals(2L, current(one, book(2, "2"), book(3, "3")))
        assertEquals(3L, current(one, book(2, "2", opened = 3), book(3, "3", opened = 9)))
        assertEquals(1L, current(book(1, "1"), book(2, "2", opened = 9, finished = true)))
        assertEquals(2L, current(one, book(2, "2", opened = 9, finished = true)))
    }

    @Test
    fun aTitleWrittenDifferentlyKeepsItsPlaceByNumber() {
        val volumes = listOf(book(6, "無職転生 ~異世界行ったら本気だす~ 6"), book(2, "無職転生 〜異世界行ったら本気だす〜 2"), book(1, "無職転生 〜異世界行ったら本気だす〜 1"))
        val stack = shelf(volumes).single() as ShelfItem.Stack
        assertEquals(listOf(1L, 2L, 6L), stack.books.map { it.id })
        assertEquals("1", stack.volume)
    }

    @Test
    fun aVolumeOnlyLookedIntoIsNotTheOneToGoOnWith() {
        val lookedInto = book(6, "6").copy(lastOpenedAt = 99)
        assertEquals(1L, BookStacks.currentOf(listOf(book(1, "1", opened = 5), book(2, "2"), lookedInto)).id)
        assertEquals(1L, BookStacks.currentOf(listOf(book(1, "1"), book(2, "2"), lookedInto)).id)
        // Progress from another device, never opened here.
        val synced = book(2, "2", opened = 1).copy(lastOpenedAt = null)
        assertEquals(2L, BookStacks.currentOf(listOf(book(1, "1"), synced, book(3, "3"))).id)
    }

    @Test
    fun aVolumeBeingReadStaysInItsStack_andTheShelfFindsTheStackAgain() {
        val other = book(9, "点と線")
        val before = shelf(listOf(other, book(1, "三体 1"), book(2, "三体 2")))
        val key = (before.last() as ShelfItem.Stack).key
        // Read lately: the volume read comes first, and its series with it.
        val after = shelf(listOf(book(1, "三体 1", opened = 5), other, book(2, "三体 2")))
        assertEquals(listOf(1L, 2L), (after.first() as ShelfItem.Stack).books.map { it.id })
        assertEquals(0, BookStacks.movedTo(after, key, openedAt = 1))
        assertNull(BookStacks.movedTo(before, key, openedAt = 1))
        assertNull(BookStacks.movedTo(listOf(ShelfItem.Single(other)), key, openedAt = 1))
    }

    @Test
    fun aFolderKeepsAVolumeOutOfItsSeries() {
        val apart = shelf(listOf(book(1, "三体 1", folder = 9), book(2, "三体 2"), book(3, "点と線", folder = 9)))
        assertEquals(listOf(2, 1), apart.map { it.books.size })
    }
}
