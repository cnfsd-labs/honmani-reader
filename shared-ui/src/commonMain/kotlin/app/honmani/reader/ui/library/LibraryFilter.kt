package app.honmani.reader.ui.library

import app.honmani.reader.data.stats.Skill
import app.honmani.reader.lookup.JapaneseText
import app.honmani.reader.lookup.Romaji
import kotlin.math.abs

/** The library's order (alias for [app.honmani.reader.data.library.LibrarySort]). */
typealias LibrarySort = app.honmani.reader.data.library.LibrarySort

/**
 * [books] in this order; by difficulty, books without one come last, in their recent order.
 * Without a [skill] yet, [LibrarySort.BEST_FIT] is [LibrarySort.EASIEST].
 */
fun LibrarySort.apply(books: List<LibraryBook>, skill: Int? = null, difficulty: (LibraryBook) -> Int?): List<LibraryBook> = when (this) {
    LibrarySort.RECENT -> books
    LibrarySort.BEST_FIT -> if (skill == null) {
        LibrarySort.EASIEST.apply(books, null, difficulty)
    } else {
        books.sortedWith(compareBy(nullsLast()) { book -> difficulty(book)?.let { abs(it - (skill + Skill.STRETCH)) } })
    }
    LibrarySort.EASIEST -> books.sortedWith(compareBy(nullsLast()) { difficulty(it) })
    LibrarySort.HARDEST -> books.sortedWith(compareBy(nullsLast(reverseOrder())) { difficulty(it) })
    LibrarySort.TITLE -> books.sortedBy { it.title }
    LibrarySort.AUTHOR -> books.sortedWith(compareBy<LibraryBook, String?>(nullsLast()) { it.author?.takeIf(String::isNotBlank) }.thenBy { it.title })
    LibrarySort.ADDED -> books.sortedByDescending { it.addedAt }
}

/**
 * Search in the library: by title or author, ignoring case, spaces and hiragana/katakana. A query
 * in Latin letters is also compared as romaji with the books' readings (`Romaji.loose`).
 */
object LibrarySearch {
    /** [reading] is the book's title and author read in kana, if known. */
    fun matches(book: LibraryBook, query: String, reading: String? = null): Boolean {
        val wanted = normalize(query)
        if (wanted.isEmpty()) return true
        if (normalize(book.title).contains(wanted) || book.author?.let { normalize(it).contains(wanted) } == true) {
            return true
        }
        if (!Romaji.isRomaji(query)) return false
        val romaji = Romaji.loose(query)
        if (romaji.isEmpty()) return false
        val text = reading ?: listOfNotNull(book.title, book.author).joinToString(" ")
        return Romaji.loose(Romaji.fromKana(text)).contains(romaji)
    }

    private fun normalize(text: String): String =
        JapaneseText.toHiragana(text).lowercase().filterNot { it.isWhitespace() || it == '　' }
}
