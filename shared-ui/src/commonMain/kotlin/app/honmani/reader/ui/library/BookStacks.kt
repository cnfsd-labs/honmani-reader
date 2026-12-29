package app.honmani.reader.ui.library

import androidx.compose.runtime.Immutable
import app.honmani.reader.data.library.SeriesTitle
import app.honmani.reader.data.settings.ShelfStacks

/** What stands on the shelf: a book, or several as one stacked cover. */
@Immutable
sealed interface ShelfItem {
    val books: List<LibraryBook>

    @Immutable
    data class Single(val book: LibraryBook) : ShelfItem {
        override val books get() = listOf(book)
    }

    /** The books of a folder ([folderId]) or the volumes of a series, in their order; [current] is on top. */
    @Immutable
    data class Stack(
        val key: String,
        val name: String,
        override val books: List<LibraryBook>,
        val current: LibraryBook,
        /** The volume [current] is, as its title writes it; null for a folder of different books. */
        val volume: String?,
        val folderId: Long?,
    ) : ShelfItem {
        val finished: Int get() = books.count { it.status == ReadingStatus.FINISHED }
    }
}

object BookStacks {
    /**
     * [books] (in the shelf's order) with folders and series put together where [stacks] says so; a stack stands where the first of
     * its books would. A folder is the reader's own doing and comes before a series. [apart]: series the reader wants as single books.
     */
    fun of(
        books: List<LibraryBook>,
        folders: Map<Long, String>,
        series: Map<Long, SeriesTitle.Part>,
        stacks: ShelfStacks,
        apart: Set<String> = emptySet(),
    ): List<ShelfItem> {
        if (stacks == ShelfStacks.OFF) return books.map(ShelfItem::Single)
        fun keyOf(book: LibraryBook): String? {
            if (book.folderId in folders) return FOLDER + book.folderId
            return series[book.id]?.key?.takeIf { stacks == ShelfStacks.FOLDERS_AND_SERIES && it !in apart }?.let { SERIES + it }
        }
        val together = books.groupBy(::keyOf)
        val placed = HashSet<String>()
        return books.mapNotNull { book ->
            val key = keyOf(book)
            val group = key?.let(together::getValue).orEmpty()
            when {
                key == null || group.size < 2 -> ShelfItem.Single(book)
                placed.add(key) -> stack(key, group, folders, series)
                else -> null
            }
        }
    }

    private fun stack(key: String, group: List<LibraryBook>, folders: Map<Long, String>, series: Map<Long, SeriesTitle.Part>): ShelfItem.Stack {
        // By the series, not by how each volume writes its name ("~" in one, "〜" in the others), which would come before the number.
        val names = group.mapNotNull { series[it.id] }.groupBy({ it.key }, { it.name }).mapValues { (_, written) -> written.min() }
        val inOrder = group.sortedWith(compareBy({ series[it.id]?.let { part -> names.getValue(part.key) } ?: it.title }, { series[it.id]?.number ?: 0 }, { it.title }))
        val current = currentOf(inOrder)
        val folderId = if (key.startsWith(FOLDER)) group.first().folderId else null
        val first = inOrder.firstNotNullOfOrNull { series[it.id] }
        val oneSeries = first != null && inOrder.all { series[it.id]?.key == first.key }
        return ShelfItem.Stack(
            key = key,
            name = folderId?.let(folders::getValue) ?: first?.name ?: inOrder.first().title,
            books = inOrder,
            current = current,
            volume = if (oneSeries) series[current.id]?.let { it.volume ?: it.number.toString() } else null,
            folderId = folderId,
        )
    }

    /**
     * The book to go on with: the last one read, or the next unfinished one after it once it is finished; without any, the first.
     * One that was only opened and left on its first page does not count, nor does it matter if a book's progress came from another device.
     */
    fun currentOf(inOrder: List<LibraryBook>): LibraryBook {
        val begun = inOrder.filter { it.status != ReadingStatus.NOT_STARTED }
        val last = begun.filter { it.lastOpenedAt != null }.maxByOrNull { it.lastOpenedAt!! }
            ?: begun.firstOrNull { it.status == ReadingStatus.READING }
            ?: begun.lastOrNull()
        if (last?.status == ReadingStatus.READING) return last
        val after = inOrder.drop(inOrder.indexOf(last) + 1)
        return after.firstOrNull { it.status != ReadingStatus.FINISHED }
            ?: inOrder.firstOrNull { it.status != ReadingStatus.FINISHED }
            ?: last ?: inOrder.first()
    }

    /** Where the stack [key] went on the shelf while it was open: reading a volume brings it to the front. Null if it kept its place or is gone. */
    fun movedTo(items: List<ShelfItem>, key: String, openedAt: Int): Int? =
        items.indexOfFirst { it is ShelfItem.Stack && it.key == key }.takeIf { it >= 0 && it != openedAt }

    /** The series key of a stack the reader takes apart; null for a folder. */
    fun seriesKey(stackKey: String): String? = stackKey.takeIf { it.startsWith(SERIES) }?.removePrefix(SERIES)

    private const val FOLDER = "folder:"
    private const val SERIES = "series:"
}
