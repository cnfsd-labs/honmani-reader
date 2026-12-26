package app.honmani.reader.ui.reader

import app.honmani.reader.data.library.Around
import app.honmani.reader.data.library.BookText
import app.honmani.reader.data.library.BookmarkEntity
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** Places in a book as ttu counts them: the reading position is the number of characters before it. */
object BookPlace {
    /** The place at [fraction] (0 to 1) of a book of [total] characters. */
    fun charactersAt(fraction: Float, total: Int): Long =
        (fraction.coerceIn(0f, 1f).toDouble() * total).roundToLong().coerceIn(0L, total.toLong().coerceAtLeast(0))

    /** How far in the book [characters] of [total] is, 0 to 100. */
    fun percent(characters: Long, total: Long): Int =
        if (total <= 0) 0 else percent((characters.toDouble() / total).toFloat())

    /** [progress] (0 to 1) as the percentage shown everywhere: rounded, 100 only at the very end. */
    fun percent(progress: Float): Int =
        if (progress >= 1f) 100 else (progress * 100).roundToInt().coerceIn(0, 99)

    /** How far (0 to 1) [characters] of [total] is, for the slider. */
    fun fraction(characters: Long, total: Int): Float =
        if (total <= 0) 0f else (characters.toDouble() / total).toFloat().coerceIn(0f, 1f)

    /** A bookmark's name from the text at its place: the first [length] characters, blanks tidied; null if there is none. */
    fun defaultName(after: String, length: Int = NAME_LENGTH): String? {
        val tidy = after.replace(Regex("\\s+"), " ").trim()
        if (tidy.isEmpty()) return null
        return tidy.substring(0, tidy.offsetByCodePoints(0, minOf(length, tidy.codePointCount(0, tidy.length))))
    }

    /**
     * The text at a place, for the reader menu's slider: what follows it on its line, else what
     * comes before it (at the end of a paragraph), blanks tidied; null where there is none.
     */
    fun preview(around: Around?): String? = around?.let { defaultName(it.after) ?: defaultName(it.before) }

    /**
     * The bookmark at [characters], the page the reader is on: there is at most one per place
     * (sync knows a bookmark by its place), so a second "Add bookmark" there would replace it.
     */
    fun bookmarkAt(bookmarks: List<BookmarkEntity>, characters: Long): BookmarkEntity? =
        bookmarks.firstOrNull { it.characters == characters }

    /** A bookmark at [characters] of [text], named after what is written there, else [fallbackName]. */
    fun newBookmark(contentHash: String, text: BookText, characters: Long, fallbackName: String, now: Long) = BookmarkEntity(
        contentHash = contentHash,
        name = defaultName(text.around(characters.toInt())?.after.orEmpty()) ?: fallbackName,
        characters = characters,
        total = text.total.toLong(),
        createdAt = now,
    )

    /**
     * The place of a list in reading order ([sorted] ascending) that a reader at [here] passed
     * last, which the list starts scrolled to so the places ahead follow it; null if there is none.
     */
    fun lastPassed(sorted: List<Long>, here: Long?): Int? {
        if (here == null) return null
        return sorted.indexOfLast { it <= here }.takeIf { it >= 0 }
    }

    const val NAME_LENGTH = 20
}
