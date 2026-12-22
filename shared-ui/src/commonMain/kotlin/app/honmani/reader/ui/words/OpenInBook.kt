package app.honmani.reader.ui.words

import app.honmani.reader.data.manga.MangaLibrarySnapshot
import app.honmani.reader.data.words.MangaPlace
import app.honmani.reader.data.words.WordLookupEntity

/** Where a saved word's "Open in book" leads. */
sealed interface WordPlace {
    /** A book to open and, if known, ttu's character count to open it at. */
    data class Book(val bookId: Long, val position: Long?) : WordPlace

    data class Manga(val place: MangaPlace) : WordPlace
}

/** What is there to open: the ids of the books in the library and the chapters of manga on this device. */
data class OpenablePlaces(val bookIds: Set<Long> = emptySet(), val mangaChapters: Set<Pair<String, String>> = emptySet()) {
    fun has(place: MangaPlace) = (place.series to place.chapter) in mangaChapters

    companion object {
        fun mangaChapters(library: MangaLibrarySnapshot): Set<Pair<String, String>> =
            library.chapters.filter { it.isDownloaded }.mapTo(HashSet()) { it.seriesId to it.canonicalChapterKey }
    }
}

/**
 * "Open in book" on a saved word: the place of its latest lookup with a known position in a book
 * still in the library, or on a manga page still on the device; else (lookups saved before positions
 * were kept, or in a book where the page could not measure one) the book of its latest sentence,
 * opened where the reader left it.
 */
object OpenInBook {
    /** The place to open for a word with these [lookups]; null: none. */
    fun placeOf(lookups: List<WordLookupEntity>, openable: OpenablePlaces): WordPlace? {
        val withSentence = lookups.filter { it.sentence.isNotBlank() }.sortedByDescending { it.lookedUpAt }
        return withSentence.firstNotNullOfOrNull { lookup ->
            val manga = lookup.manga
            when {
                manga != null -> WordPlace.Manga(manga).takeIf { openable.has(manga) }
                lookup.position != null && lookup.bookId in openable.bookIds -> WordPlace.Book(lookup.bookId!!, lookup.position)
                else -> null
            }
        } ?: withSentence.firstOrNull { it.bookId in openable.bookIds }?.let { WordPlace.Book(it.bookId!!, null) }
    }
}
